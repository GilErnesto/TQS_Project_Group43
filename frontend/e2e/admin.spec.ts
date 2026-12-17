import { expect, test, type Page, type Route } from '@playwright/test'
import AxeBuilder from '@axe-core/playwright'

const RUI= { id: 'ad1', name: 'Rui Matos', email: 'rui@penedomove.test', role: 'ADMIN', clientId: null, status: 'ACTIVE' }
const SHOTS= process.env.SHOTS ?? 'test-results/shots'

const CLIENTS= [
  { id: 'c1', name: 'Demo Municipality', type: 'MUNICIPALITY', slaAvailabilityTargetPct: 95, slaTicketTargetPct: 90, commissionPct: 10 },
  { id: 'c2', name: 'Demo Tourism Company', type: 'TOURISM_COMPANY', slaAvailabilityTargetPct: 90, slaTicketTargetPct: 90, commissionPct: 12 },
]

const ZONE= {
  id: 'z1', clientId: 'c1', name: 'Vila Pouca de Aguiar',
  area: { type: 'MultiPolygon', coordinates: [[[[-7.78, 41.4], [-7.5, 41.4], [-7.5, 41.6], [-7.78, 41.6], [-7.78, 41.4]]]] },
}

function json(route: Route, body: unknown, status= 200) {
  return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) })
}

async function fakeBackend(page: Page) {
  const hubs= [
    { code: 'HUB-01', clientId: 'c1', name: 'Praça da República', location: { lat: 41.5006, lon: -7.6447 }, capacity: 60, vehicles: 50 },
    { code: 'HUB-07', clientId: 'c2', name: 'Miradouro', location: { lat: 41.51, lon: -7.63 }, capacity: 20, vehicles: 2 },
  ]
  const fleet= [
    { code: 'EB-001', type: 'E_BIKE', model: 'Urban 2', state: 'AVAILABLE', batteryPercent: 87, hubCode: 'HUB-01', clientId: 'c1', clientName: 'Demo Municipality', lastReadingAt: new Date().toISOString(), telemetryOverdue: false, position: { lat: 41.5006, lon: -7.6447 } },
    { code: 'EB-002', type: 'E_BIKE', model: 'Urban 2', state: 'MAINTENANCE', batteryPercent: 40, hubCode: 'HUB-01', clientId: 'c1', clientName: 'Demo Municipality', lastReadingAt: new Date(Date.now() - 3_600_000).toISOString(), telemetryOverdue: true, position: { lat: 41.5009, lon: -7.6440 } },
    { code: 'ES-003', type: 'E_SCOOTER', model: 'Step', state: 'IN_USE', batteryPercent: 63, hubCode: null, clientId: 'c2', clientName: 'Demo Tourism Company', lastReadingAt: new Date().toISOString(), telemetryOverdue: false, position: { lat: 41.5052, lon: -7.6390 } },
  ]
  const accounts= [
    { id: 'a1', name: 'Carlos Antunes', email: 'carlos@example.com', role: 'CLIENT_MANAGER', clientId: 'c1', status: 'ACTIVE' },
    RUI,
  ]
  const zones= [ZONE]
  let alertOpen= true
  let charged= false
  const maria= { id: 'trip1', user: { id: 'u1', name: 'Maria Silva' }, startedAt: new Date(Date.now() - 50 * 3_600_000).toISOString(), endedAt: null }
  let assignee= { id: 'tech1', name: 'Sofia Reis' }

  await page.route(url => url.pathname.startsWith('/api/'), async route => {
    const request= route.request()
    const url= new URL(request.url())
    const key= `${request.method()} ${url.pathname}`
    const body= request.postDataJSON?.() ?? null
    const ticket= () => ({
      id: 't1', vehicleCode: 'EB-002', hubCode: 'HUB-01', clientName: 'Demo Municipality', faultCode: 'BRAKE', severity: 'BLOCKING',
      status: 'ASSIGNED', openedAt: new Date(Date.now() - 26 * 3_600_000).toISOString(),
      slaDeadline: new Date(Date.now() - 2 * 3_600_000).toISOString(), timeLeft: -120, urgency: 'OVERDUE', assignee,
    })
    const soon= () => ({
      id: 't2', vehicleCode: 'EB-003', hubCode: 'HUB-01', clientName: 'Demo Municipality', faultCode: 'GPS', severity: 'MINOR',
      status: 'OPEN', openedAt: new Date(Date.now() - 50 * 3_600_000).toISOString(),
      slaDeadline: new Date(Date.now() + 3 * 3_600_000).toISOString(), timeLeft: 180, urgency: 'DUE_SOON', assignee: null,
    })
    const alert= () => ({
      id: 'al1', vehicleCode: 'ES-003', userName: 'Marta Silva', userEmail: 'marta@example.com', zoneName: 'Vila Pouca de Aguiar',
      position: { lat: 41.62, lon: -7.6 }, readingAt: new Date().toISOString(), raisedAt: new Date().toISOString(),
      status: alertOpen ? 'OPEN' : 'CLOSED', closedAt: alertOpen ? null : new Date().toISOString(),
      closeReason: alertOpen ? null : 'ADMIN', closedBy: alertOpen ? null : RUI.email,
    })
    switch (key) {
      case 'GET /api/auth/me': return route.fulfill({ status: 401 })
      case 'GET /api/clients': return route.fulfill({
        status: 200, contentType: 'application/json', headers: { 'Set-Cookie': 'XSRF-TOKEN=e2e; Path=/' },
        body: JSON.stringify(CLIENTS.map(({ id, name, type }) => ({ id, name, type }))),
      })
      case 'POST /api/auth/login': return json(route, RUI)
      case 'GET /api/admin/clients': return json(route, CLIENTS)
      case 'GET /api/admin/clients/c1': return json(route, CLIENTS[0])
      case 'GET /api/admin/client-changes': return json(route, [])
      case 'GET /api/admin/hub-changes': return json(route, [
        { hubCode: 'HUB-01', action: 'UPDATED', before: { name: 'Praça', location: hubs[0].location, capacity: 40 },
          after: { name: 'Praça da República', location: hubs[0].location, capacity: 60 }, changedBy: RUI.email,
          changedAt: new Date(Date.now() - 86_400_000).toISOString() },
      ])
      case 'GET /api/admin/closed-tickets': return json(route, [{
        id: 't9', vehicleCode: 'EB-005', hubCode: 'HUB-01', clientName: 'Demo Municipality', faultCode: 'BRAKE', severity: 'BLOCKING',
        openedAt: new Date(Date.now() - 48 * 3_600_000).toISOString(), closedAt: new Date(Date.now() - 30 * 3_600_000).toISOString(),
        closedWithinSla: true, repairNotes: 'Pastilhas trocadas', damageCause: 'Queda na rua',
        billing: charged ? 'CHARGED' : 'FREE', chargedTrip: charged ? maria : null,
      }])
      case 'PUT /api/admin/tickets/t9/billing':
        charged= true
        return json(route, { ticketId: 't9', vehicleCode: 'EB-005', billing: 'CHARGED', chargedTrip: maria })
      case 'GET /api/admin/hubs': {
        const clientId= url.searchParams.get('clientId')
        return json(route, clientId ? hubs.filter(hub => hub.clientId === clientId) : hubs)
      }
      case 'POST /api/admin/hubs':
        hubs.push({ ...body, vehicles: 0 })
        return json(route, { ...body, vehicles: 0 }, 201)
      case 'GET /api/admin/vehicles': {
        const states= url.searchParams.getAll('state')
        const clientId= url.searchParams.get('clientId')
        return json(route, fleet.filter(v => (states.length === 0 || states.includes(v.state)) && (!clientId || v.clientId === clientId)))
      }
      case 'GET /api/admin/vehicles/ES-003': {
        const { code, type, model, clientId, hubCode, state, batteryPercent, lastReadingAt }= fleet[2]
        return json(route, { code, type, model, clientId, hubCode, state, batteryPercent, lastReadingAt })
      }
      case 'GET /api/admin/vehicles/ES-003/history': return json(route, [])
      case 'GET /api/admin/vehicles/EB-002': {
        const { code, type, model, clientId, hubCode, state, batteryPercent, lastReadingAt }= fleet[1]
        return json(route, { code, type, model, clientId, hubCode, state, batteryPercent, lastReadingAt })
      }
      case 'GET /api/admin/vehicles/EB-002/history': return json(route, [
        { from: 'AVAILABLE', to: 'MAINTENANCE', hubCode: 'HUB-01', cause: 'MANUAL', changedBy: RUI.email, changedAt: new Date(Date.now() - 86_400_000).toISOString() },
      ])
      case 'POST /api/admin/vehicles/EB-002/state':
        fleet[1]= { ...fleet[1], state: body.state }
        return json(route, fleet[1])
      case 'GET /api/admin/accounts': return json(route, accounts)
      case 'POST /api/admin/accounts': {
        const created= { id: 'a9', name: body.name, email: body.email, role: body.role, clientId: body.clientId ?? null, status: 'PENDING_PASSWORD' }
        accounts.push(created)
        return json(route, created, 201)
      }
        case 'GET /api/admin/sent-emails': return json(route, [{
          to: url.searchParams.get('to'), subject: 'Set your PenedoMove password',
          body: 'Set your password: http://localhost:5174/set-password?token=e2e', link: 'http://localhost:5174/set-password?token=e2e',
        }])
      case 'GET /api/admin/role-changes': return json(route, [])
      case 'GET /api/admin/tickets': return json(route, [ticket(), soon()]
        .filter(item => !url.searchParams.get('urgency') || item.urgency === url.searchParams.get('urgency')))
      case 'GET /api/admin/technicians': return json(route, [{ id: 'tech1', name: 'Sofia Reis' }, { id: 'tech2', name: 'Luís Matos' }])
      case 'PUT /api/admin/tickets/t1/assignee':
        assignee= { id: 'tech2', name: 'Luís Matos' }
        return json(route, ticket())
      case 'GET /api/admin/zones': return json(route, zones)
      case 'POST /api/admin/zones': {
        const zone= { id: `z${zones.length + 1}`, ...body }
        zones.push(zone)
        return json(route, zone, 201)
      }
      case 'GET /api/admin/zone-alerts': return json(route, url.searchParams.get('status') === 'CLOSED'
        ? (alertOpen ? [] : [alert()])
        : (alertOpen ? [alert()] : []))
      case 'POST /api/admin/zone-alerts/al1/close':
        alertOpen= false
        return json(route, alert())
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
  await page.getByLabel('Email').fill(RUI.email)
  await page.getByLabel('Palavra-passe').fill('correct-horse')
  await page.getByRole('button', { name: 'Entrar' }).click()

  await expect(page).toHaveURL(/\/admin$/)
  await expect(page.getByRole('main')).toBeVisible()
  const results= await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa']).analyze()
  const serious= results.violations.filter(violation => violation.impact === 'serious' || violation.impact === 'critical')
  expect(serious.flatMap(violation => violation.nodes.map(node => `${violation.id} [${violation.impact}] ${String(node.target[0])}`)), 'serious or critical accessibility violations').toEqual([])
})

test('an admin manages clients, hubs, fleet, accounts, tickets and zones', async ({ page }, info) => {
  const consoleErrors: string[]= []
  page.on('console', message => {
    if (message.type() === 'error' && !message.text().includes('401')) {
      consoleErrors.push(message.text())
    }
  })
  await fakeBackend(page)
  await page.goto('/entrar')
  await page.getByLabel('Email').fill(RUI.email)
  await page.getByLabel('Palavra-passe').fill('correct-horse')
  await page.getByRole('button', { name: 'Entrar' }).click()

  await expect(page).toHaveURL(/\/admin$/)
  const box= page.getByRole('link', { name: /Demo Municipality/ })
  await expect(box).toContainText('1 hub, 50 veículos nos hubs')
  await expect(page.getByRole('link', { name: 'Tickets, 1 atrasado' })).toBeVisible()
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-a1-clients.png`, fullPage: true })
  await noSidewaysScroll(page)

  await box.click()
  await expect(page.getByRole('heading', { name: 'Demo Municipality', level: 2 })).toBeVisible()
  await page.getByRole('button', { name: 'Adicionar hub' }).click()
  const hubForm= page.getByRole('form', { name: 'Novo hub' })
  await hubForm.getByLabel('Código').fill('hub-09')
  await hubForm.getByLabel('Nome').fill('Mercado')
  await page.locator('.pick-map').click({ position: { x: 120, y: 90 } })
  await expect(hubForm.getByLabel('Latitude')).not.toHaveValue('')
  await hubForm.getByLabel('Capacidade').fill('8')
  await page.waitForTimeout(800)
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-a2-client.png`, fullPage: true })
  await noSidewaysScroll(page)
  await hubForm.getByRole('button', { name: 'Criar hub' }).click()
  await expect(page.getByText('Hub HUB-09 criado.')).toBeVisible()
  await expect(page.getByRole('region', { name: 'Hubs' }).getByText('Mercado')).toBeVisible()
  await page.getByText('Histórico de HUB-01').click()
  await expect(page.getByText('Lugares: 40 para 60')).toBeVisible()

  await page.getByRole('link', { name: 'Frota' }).click()
  await expect(page.locator('path.vehicle-dot')).toHaveCount(3)
  await expect(page.locator('path.vehicle-dot.moving')).toHaveCount(1)
  await page.waitForTimeout(600)
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-a2b-live-fleet.png`, fullPage: true })
  await noSidewaysScroll(page)
  await page.locator('path.vehicle-dot.moving').click()
  await expect(page).toHaveURL(/\/admin\/frota\/ES-003$/)
  await page.goBack()
  await page.getByLabel('Em manutenção').check()
  await expect(page.getByText('1 veículo', { exact: true })).toBeVisible()
  await page.getByRole('link', { name: /EB-002/ }).click()
  await expect(page.getByText('À mão, por rui@penedomove.test')).toBeVisible()
  await page.getByRole('button', { name: 'Tirar da manutenção' }).click()
  await expect(page.getByText('EB-002 está disponível.')).toBeVisible()
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-a3-vehicle.png`, fullPage: true })
  await noSidewaysScroll(page)

  await page.getByRole('link', { name: 'Contas' }).click()
  await page.getByRole('button', { name: 'Criar conta' }).click()
  const accountForm= page.getByRole('form', { name: 'Nova conta' })
  await accountForm.getByLabel('Nome').fill('Luís Matos')
  await accountForm.getByLabel('Email').fill('luis@example.com')
  await accountForm.getByLabel('Técnico').check()
  await accountForm.getByRole('button', { name: 'Criar conta e enviar email' }).click()
  await expect(page.getByText('Conta criada. Luís Matos recebe um email para definir a palavra-passe.')).toBeVisible()
  await expect(page.getByLabel('Ligação', { exact: true })).toHaveValue('http://localhost:5174/set-password?token=e2e')
  await expect(page.getByRole('link', { name: 'Abrir ligação' })).toBeVisible()
  await expect(page.getByRole('listitem', { name: 'Rui Matos' }).getByText('A sua conta')).toBeVisible()
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-a4-accounts.png`, fullPage: true })
  await noSidewaysScroll(page)

  await page.getByRole('link', { name: 'Tickets, 1 atrasado' }).click()
  await expect(page.getByRole('listitem', { name: 'EB-003' }).getByText('Faltam 3 h')).toHaveClass(/due-soon/)
  const row= page.getByRole('listitem', { name: 'EB-002' })
  await row.getByLabel('Técnico para EB-002').selectOption('tech2')
  await row.getByRole('button', { name: 'Atribuir' }).click()
  await expect(page.getByText('EB-002 está agora com Luís Matos.')).toBeVisible()
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-a5-tickets.png`, fullPage: true })
  await noSidewaysScroll(page)

  await page.getByLabel('Fechados').check()
  const closed= page.getByRole('listitem', { name: 'EB-005' })
  await expect(closed).toContainText('Reparação gratuita')
  await closed.getByRole('button', { name: 'Cobrar ao último utilizador' }).click()
  await closed.getByRole('button', { name: 'Sim, cobrar a reparação' }).click()
  await expect(page.getByText('Reparação de EB-005 cobrada a Maria Silva.')).toBeVisible()
  await expect(closed).toContainText('Cobrada a Maria Silva')
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-a7-closed.png`, fullPage: true })
  await noSidewaysScroll(page)

  await page.getByRole('link', { name: 'Zonas, 1 alerta aberto' }).click()
  await page.getByRole('listitem', { name: 'ES-003' }).getByRole('button', { name: 'Fechar alerta' }).click()
  await expect(page.getByText('Nenhum veículo está fora da sua zona.')).toBeVisible()
  await page.getByRole('button', { name: 'Nova zona' }).click()
  const zoneForm= page.getByRole('form', { name: 'Nova zona' })
  await zoneForm.getByLabel('Nome').fill('Centro')
  const map= page.locator('.zone-map')
  await map.click({ position: { x: 100, y: 100 } })
  await map.click({ position: { x: 220, y: 110 } })
  await map.click({ position: { x: 160, y: 220 } })
  await expect(zoneForm.getByText('3 pontos marcados')).toBeVisible()
  await page.waitForTimeout(800)
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-a6-zones.png`, fullPage: true })
  await noSidewaysScroll(page)
  await zoneForm.getByRole('button', { name: 'Criar zona' }).click()
  await expect(page.getByText('Zona Centro criada.')).toBeVisible()
  await expect(page.getByRole('listitem', { name: 'Centro' })).toBeVisible()
  expect(consoleErrors).toEqual([])
})
