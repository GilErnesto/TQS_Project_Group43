import { expect, test, type Page, type Route } from '@playwright/test'
import AxeBuilder from '@axe-core/playwright'

const CARLOS= { id: 'm1', name: 'Carlos Antunes', email: 'carlos@example.com', role: 'CLIENT_MANAGER', clientId: 'c1', status: 'ACTIVE' }
const SHOTS= process.env.SHOTS ?? 'test-results/shots'

function json(route: Route, body: unknown, status= 200) {
  return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) })
}

function usage(period: string, from: string, to: string) {
  return {
    period, from, to,
    total: { trips: 42, minutesInUse: 1100, utilizationRate: 0.0312 },
    byHub: [
      { hubCode: 'HUB-01', hubName: 'Praça da República', trips: 30, minutesInUse: 800, utilizationRate: 0.05 },
      { hubCode: 'HUB-02', hubName: 'Vila Alta', trips: 12, minutesInUse: 300, utilizationRate: 0.0125 },
    ],
    byVehicleType: [
      { vehicleType: 'E_BIKE', trips: 40, minutesInUse: 1050, utilizationRate: 0.04 },
      { vehicleType: 'E_SCOOTER', trips: 2, minutesInUse: 50, utilizationRate: 0.002 },
    ],
  }
}

const SLA= {
  period: 'WEEK', from: '2026-12-07', to: '2026-12-13',
  targets: { availabilityPct: 90, ticketsWithinSlaPct: 95 },
  hubs: [
    { hubCode: 'HUB-01', hubName: 'Praça da República', availabilityPct: 98.5, belowTarget: false, days: [] },
    {
      hubCode: 'HUB-02', hubName: 'Vila Alta', availabilityPct: 71, belowTarget: true,
      days: [
        { date: '2026-12-07', availabilityPct: 100, belowTarget: false },
        { date: '2026-12-08', availabilityPct: 42, belowTarget: true },
      ],
    },
  ],
  tickets: { due: 4, withinSla: 3, withinSlaPct: 75, belowTarget: true },
}

const closedTicket= {
  id: 't9', vehicleCode: 'EB-004', hubCode: 'HUB-02', faultCode: 'BRAKE', severity: 'BLOCKING', status: 'CLOSED',
  openedAt: '2026-12-08T09:00:00Z', slaDeadline: '2026-12-09T09:00:00Z', closedAt: '2026-12-08T15:30:00Z', closedWithinSla: true,
}

async function fakeBackend(page: Page) {
  let decided= false
  await page.route(url => url.pathname.startsWith('/api/'), async route => {
    const request= route.request()
    const url= new URL(request.url())
    const key= `${request.method()} ${url.pathname}`
    switch (key) {
      case 'GET /api/auth/me': return route.fulfill({ status: 401 })
      case 'GET /api/clients': return route.fulfill({
        status: 200, contentType: 'application/json', headers: { 'Set-Cookie': 'XSRF-TOKEN=e2e; Path=/' },
        body: JSON.stringify([{ id: 'c1', name: 'Demo Municipality', type: 'MUNICIPALITY' }]),
      })
      case 'POST /api/auth/login': return json(route, CARLOS)
      case 'GET /api/client/kpis': return json(route, url.searchParams.get('period') === 'MONTH'
        ? usage('MONTH', '2026-12-01', '2026-12-31')
        : usage('WEEK', '2026-12-07', '2026-12-13'))
      case 'GET /api/client/sla': return json(route, SLA)
      case 'GET /api/client/users': return json(route, [
        CARLOS,
        { id: 'u1', name: 'Marta Silva', email: 'marta@example.com', role: 'USER' },
      ])
      case 'GET /api/client/hubs': return json(route, [
        { code: 'HUB-01', name: 'Praça da República', location: { lat: 41.5006, lon: -7.6447 }, capacity: 20, vehicles: 2 },
        { code: 'HUB-02', name: 'Vila Alta', location: { lat: 41.5065, lon: -7.6395 }, capacity: 8, vehicles: 0 },
      ])
      case 'GET /api/client/vehicles': return json(route, [
        { id: 'EB-001', type: 'E_BIKE', state: 'AVAILABLE', batteryPercent: 87, hubCode: 'HUB-01', lastReadingAt: null, position: { lat: 41.5006, lon: -7.6447 } },
        { id: 'EB-002', type: 'E_BIKE', state: 'MAINTENANCE', batteryPercent: 40, hubCode: 'HUB-01', lastReadingAt: null, position: null },
        { id: 'ES-003', type: 'E_SCOOTER', state: 'IN_USE', batteryPercent: 63, hubCode: null, lastReadingAt: null, position: { lat: 41.5040, lon: -7.6420 } },
      ])
      case 'GET /api/client/tickets/t9': return json(route, {
        ...closedTicket, repairNotes: 'Troquei as pastilhas dos travões e ajustei o cabo.\nTestei numa volta ao hub.',
        damageCause: 'Desgaste normal de uso.',
      })
      case 'GET /api/client/tickets': return json(route, url.searchParams.get('status') === 'CLOSED' ? [closedTicket] : [
        {
          id: 't1', vehicleCode: 'EB-002', hubCode: 'HUB-01', faultCode: 'BRAKE', severity: 'BLOCKING', status: 'ASSIGNED',
          openedAt: new Date(Date.now() - 26 * 3_600_000).toISOString(),
          slaDeadline: new Date(Date.now() - 2 * 3_600_000).toISOString(), closedAt: null, closedWithinSla: null,
        },
      ])
      case 'GET /api/client/revenue': return json(route, {
        month: '2026-12', commissionPct: 10, paidCharges: 128, totalCharged: 642.5, commission: 64.25, net: 578.25, unpaidTotal: 8.5,
        unpaid: [
          { id: 'x1', kind: 'TRIP', vehicleCode: 'EB-002', chargedAt: '2026-12-03T10:00:00Z', amount: 4.5, status: 'UNPAID' },
          { id: 'x2', kind: 'NO_SHOW', vehicleCode: 'ES-003', chargedAt: '2026-12-04T10:00:00Z', amount: 4, status: 'PENDING' },
        ],
      })
      case 'GET /api/client/resident-requests': return json(route, [{
        id: 'r1', accountId: 'u1', name: 'Marta Silva', email: 'marta@example.com',
        status: decided ? 'APPROVED' : 'PENDING', requestedAt: '2026-12-08T10:00:00Z',
      }])
      case 'POST /api/client/resident-requests/r1/approve':
        decided= true
        return json(route, {})
      default: return json(route, { message: `No fake for ${key}` }, 404)
    }
  })
}

async function noSidewaysScroll(page: Page) {
  const overflow= await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth)
  expect(overflow).toBeLessThanOrEqual(0)
}

test('has no serious accessibility violations on the home screen', async ({ page }) => {
  await fakeBackend(page)
  await page.goto('/entrar')
  await page.getByLabel('Email').fill('carlos@example.com')
  await page.getByLabel('Palavra-passe').fill('correct-horse')
  await page.getByRole('button', { name: 'Entrar' }).click()

  await expect(page).toHaveURL(/\/gestor$/)
  await expect(page.getByRole('main')).toBeVisible()
  const results= await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa']).analyze()
  const serious= results.violations.filter(violation => violation.impact === 'serious' || violation.impact === 'critical')
  expect(serious.flatMap(violation => violation.nodes.map(node => `${violation.id} [${violation.impact}] ${String(node.target[0])}`)), 'serious or critical accessibility violations').toEqual([])
})

test('a client manager reads the indicators, the fleet and the tickets, and approves a resident', async ({ page }, info) => {
  await fakeBackend(page)
  await page.goto('/entrar')
  await page.getByLabel('Email').fill('carlos@example.com')
  await page.getByLabel('Palavra-passe').fill('correct-horse')
  await page.getByRole('button', { name: 'Entrar' }).click()

  await expect(page).toHaveURL(/\/gestor$/)
  await expect(page.getByRole('heading', { name: 'Demo Municipality' })).toBeVisible()
  await expect(page.getByRole('heading', { name: 'Semana de 7 a 13 de dezembro' })).toBeVisible()
  await expect(page.getByRole('row', { name: /HUB-02/ }).getByText('Abaixo da meta')).toBeVisible()
  await expect(page.getByRole('link', { name: 'Exportar PDF' })).toHaveAttribute('href', /format=PDF/)
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-m1-indicators.png`, fullPage: true })
  await noSidewaysScroll(page)

  await page.getByText('Mês').click()
  await expect(page.getByRole('heading', { name: 'dezembro de 2026' })).toBeVisible()
  await expect(page.getByText('A disponibilidade e os prazos dos tickets contam-se por dia ou por semana.')).toBeVisible()

  await page.getByRole('link', { name: 'Frota' }).click()
  await expect(page.getByText('1 em manutenção')).toBeVisible()
  await expect(page.locator('path.vehicle-dot.moving')).toHaveCount(1)
  await expect(page.getByRole('list', { name: 'Pontos no mapa' })).toContainText('Em viagem')
  await page.getByTitle('Praça da República: 2 veículos').click()
  await expect(page.getByText('2 de 20 lugares ocupados')).toBeVisible()
  await page.waitForTimeout(600)
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-m2-fleet.png`, fullPage: true })
  await noSidewaysScroll(page)

  await page.getByRole('link', { name: 'Tickets' }).click()
  await expect(page.getByText('Prazo ultrapassado')).toBeVisible()
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-m3-tickets.png`, fullPage: true })
  await noSidewaysScroll(page)

  await page.getByRole('link', { name: 'Receitas' }).click()
  await expect(page.getByRole('heading', { name: 'Receitas de dezembro de 2026' })).toBeVisible()
  await expect(page.getByRole('row', { name: /Valor líquido/ })).toContainText('578,25')
  await expect(page.getByRole('region', { name: 'Por pagar' }).getByRole('listitem')).toHaveCount(2)
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-m7-revenue.png`, fullPage: true })
  await noSidewaysScroll(page)

  await page.getByRole('link', { name: 'Residentes, 1 à espera' }).click()
  await page.getByRole('button', { name: 'Aprovar Marta Silva' }).click()
  await expect(page.getByText('Não há pedidos à espera.')).toBeVisible()
  await expect(page.getByRole('link', { name: 'Residentes', exact: true })).toBeVisible()
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-m4-residents.png`, fullPage: true })
  await noSidewaysScroll(page)

  await page.getByRole('link', { name: 'Utilizadores' }).click()
  await expect(page.getByRole('region', { name: 'Residentes aprovados' }).getByText('Marta Silva')).toBeVisible()
  await expect(page.getByRole('region', { name: 'Gestores' }).getByText('Carlos Antunes')).toBeVisible()
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-m5-users.png`, fullPage: true })
  await noSidewaysScroll(page)
})

test('a closed ticket opens a dialog with what the technician wrote', async ({ page }, info) => {
  await fakeBackend(page)
  await page.goto('/entrar')
  await page.getByLabel('Email').fill('carlos@example.com')
  await page.getByLabel('Palavra-passe').fill('correct-horse')
  await page.getByRole('button', { name: 'Entrar' }).click()
  await page.getByRole('link', { name: 'Tickets' }).click()
  await page.getByLabel('Fechados').check()

  const open= page.getByRole('button', { name: 'Ver detalhes do EB-004' })
  await open.click()

  const dialog= page.getByRole('dialog', { name: 'Ticket fechado do EB-004' })
  await expect(dialog.getByText('Troquei as pastilhas dos travões e ajustei o cabo.')).toBeVisible()
  await expect(dialog.getByText('Desgaste normal de uso.')).toBeVisible()
  await page.waitForTimeout(300)
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-m6-ticket-detail.png` })
  await noSidewaysScroll(page)

  await page.keyboard.press('Escape')
  await expect(dialog).toBeHidden()
  await expect(open).toBeFocused()
})
