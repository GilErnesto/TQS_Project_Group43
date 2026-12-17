import { expect, test, type Page, type Route } from '@playwright/test'
import AxeBuilder from '@axe-core/playwright'

const SOFIA= { id: 's1', name: 'Sofia Costa', email: 'sofia@penedomove.pt', role: 'TECHNICIAN', clientId: null, status: 'ACTIVE' }
const SHOTS= process.env.SHOTS ?? 'test-results/shots'

function hoursFromNow(hours: number): string {
  return new Date(Date.now() + hours * 3_600_000).toISOString()
}

function ticket(id: string, vehicleCode: string, timeLeft: number, urgency: string, assignee: unknown) {
  return {
    id, vehicleCode, hubCode: 'HUB-01', clientName: 'Demo Municipality', faultCode: 'BRAKE', severity: 'BLOCKING',
    status: assignee ? 'ASSIGNED' : 'OPEN', openedAt: hoursFromNow(-20), slaDeadline: hoursFromNow(timeLeft / 60),
    timeLeft, urgency, assignee,
  }
}

function json(route: Route, body: unknown, status= 200) {
  return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) })
}

async function fakeBackend(page: Page) {
  let scooterTicket: unknown= null
  let bikeClosed= false
  await page.route(url => url.pathname.startsWith('/api/'), async route => {
    const request= route.request()
    const key= `${request.method()} ${new URL(request.url()).pathname}`
    switch (key) {
      case 'GET /api/auth/me': return route.fulfill({ status: 401 })
      case 'GET /api/clients': return route.fulfill({
        status: 200, contentType: 'application/json', body: '[]', headers: { 'Set-Cookie': 'XSRF-TOKEN=e2e; Path=/' },
      })
      case 'POST /api/auth/login': return json(route, SOFIA)
      case 'GET /api/technician/alerts': return json(route, scooterTicket ? [] : [{
        id: 'a1', vehicleId: 'ES-002', hubId: 'HUB-01', faultCode: 'MOTOR', readingAt: hoursFromNow(-1), status: 'OPEN', ticketId: null,
      }])
      case 'GET /api/technician/vehicles/map': return json(route, [
        {
          code: 'ES-002', type: 'E_SCOOTER', hubCode: 'HUB-01', lat: 40.6405, lon: -8.6538, lastReadingAt: hoursFromNow(-1),
          faultCode: 'MOTOR', ticket: scooterTicket,
        },
        ...(bikeClosed ? [] : [{
          code: 'EB-003', type: 'E_BIKE', hubCode: null, lat: 40.6437, lon: -8.6406, lastReadingAt: hoursFromNow(-2),
          faultCode: 'BRAKE', ticket: ticket('t3', 'EB-003', -65, 'OVERDUE', { id: 's1', name: 'Sofia Costa' }),
        }]),
        {
          code: 'EB-014', type: 'E_BIKE', hubCode: 'HUB-01', lat: 40.6380, lon: -8.6500, lastReadingAt: hoursFromNow(-3),
          faultCode: 'GPS', ticket: ticket('t4', 'EB-014', 300, 'ON_TRACK', null),
        },
      ])
      case 'POST /api/technician/alerts/a1/ticket':
        scooterTicket= { ...ticket('t9', 'ES-002', 4320, 'ON_TRACK', null), faultCode: 'MOTOR', severity: request.postDataJSON().severity }
        return json(route, { id: 'a1', status: 'TICKETED', ticketId: 't9' })
      case 'POST /api/technician/tickets/t3/close':
        bikeClosed= true
        return json(route, {
          id: 't3', vehicleCode: 'EB-003', status: 'CLOSED', closedAt: new Date().toISOString(), slaDeadline: hoursFromNow(-1),
          closedWithinSla: false, ...request.postDataJSON(), vehicleState: 'AVAILABLE',
        })
      default: return json(route, { message: `No fake for ${key}` }, 404)
    }
  })
}

async function noSidewaysScroll(page: Page) {
  const overflow= await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth)
  expect(overflow).toBeLessThanOrEqual(0)
}

async function signIn(page: Page) {
  await page.goto('/entrar')
  await page.getByLabel('Email').fill('sofia@penedomove.pt')
  await page.getByLabel('Palavra-passe').fill('correct-horse')
  await page.getByRole('button', { name: 'Entrar' }).click()
  await expect(page).toHaveURL(/\/tecnico$/)
}

test('has no serious accessibility violations on the home screen', async ({ page }) => {
  await fakeBackend(page)
  await signIn(page)
  await expect(page.getByRole('main')).toBeVisible()
  const results= await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa']).analyze()
  const serious= results.violations.filter(violation => violation.impact === 'serious' || violation.impact === 'critical')
  expect(serious.flatMap(violation => violation.nodes.map(node => `${violation.id} [${violation.impact}] ${String(node.target[0])}`)), 'serious or critical accessibility violations').toEqual([])
})

test('a technician sees the faults on the map, opens a ticket from an alert and closes her own', async ({ page }, info) => {
  await fakeBackend(page)
  await signIn(page)

  await expect(page.getByRole('heading', { name: 'Avarias sem ticket' })).toBeVisible()
  await expect(page.getByRole('heading', { name: 'Tickets por prazo' })).toBeVisible()
  await expect(page.getByTitle('ES-002: Motor, sem ticket')).toBeVisible()
  await expect(page.getByTitle('EB-003: Travões, Atrasado há 1 h 5 min')).toBeVisible()
  await expect(page.getByText('Atrasado há 1 h 5 min')).toBeVisible()
  await page.waitForTimeout(800)
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-t1-inbox.png` })
  await noSidewaysScroll(page)

  await page.getByRole('button', { name: /ES-002/ }).click()
  await expect(page.getByRole('heading', { name: 'ES-002' })).toBeVisible()
  await page.getByLabel(/Avaria menor/).check()
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-t2-open.png` })
  await page.getByRole('button', { name: 'Abrir ticket' }).click()
  await expect(page.getByRole('button', { name: 'Ficar com este ticket' })).toBeVisible()
  await expect(page.getByText('Menor')).toBeVisible()
  await noSidewaysScroll(page)

  await page.getByRole('button', { name: 'Voltar à lista' }).click()
  await page.getByTitle('EB-003: Travões, Atrasado há 1 h 5 min').click()
  await expect(page.getByRole('heading', { name: 'EB-003' })).toBeVisible()
  await page.getByRole('button', { name: 'Fechar ticket' }).click()
  await page.getByLabel('O que foi reparado').fill('Pastilhas de travão novas')
  await page.getByLabel('Causa da avaria').fill('Desgaste normal')
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-t3-close.png` })
  await noSidewaysScroll(page)
  await page.getByRole('button', { name: 'Registar e fechar' }).click()

  await expect(page.getByText('Fechado depois do prazo.')).toBeVisible()
  await expect(page.getByText('O veículo voltou a estar disponível.')).toBeVisible()
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-t4-closed.png` })

  await page.getByRole('button', { name: 'Voltar à lista' }).click()
  await expect(page.getByRole('button', { name: /EB-003/ })).toHaveCount(0)
})

test('a ticket can be opened by hand for a vehicle that did not report a fault', async ({ page }) => {
  await fakeBackend(page)
  let sent: unknown= null
  await page.route(url => url.pathname === '/api/technician/tickets', route => {
    sent= route.request().postDataJSON()
    return json(route, {}, 201)
  })
  await signIn(page)

  await page.getByRole('button', { name: 'Abrir ticket para outro veículo' }).click()
  await page.getByLabel('Código do veículo').fill('eb-020')
  await page.getByLabel('Tipo de avaria').selectOption('BATTERY')
  await page.getByLabel(/Não pode ser usado/).check()
  await page.getByRole('button', { name: 'Abrir ticket' }).click()

  await expect(page.getByText('Ticket aberto para o veículo EB-020.')).toBeVisible()
  expect(sent).toEqual({ vehicleCode: 'EB-020', faultCode: 'BATTERY', severity: 'BLOCKING' })
})
