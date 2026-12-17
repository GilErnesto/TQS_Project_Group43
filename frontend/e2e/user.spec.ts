import { expect, test, type Page, type Route } from '@playwright/test'
import AxeBuilder from '@axe-core/playwright'

const EMMA= { id: 'a1', name: 'Emma Clarke', email: 'emma@turista.pt', role: 'USER', clientId: null, status: 'ACTIVE' }
const HUBS= [
  { code: 'HUB-01', clientId: 'c1', name: 'Largo da Feira', lat: 40.6405, lon: -8.6538, available: { E_BIKE: 2, E_SCOOTER: 1 } },
  { code: 'HUB-02', clientId: 'c1', name: 'Estação', lat: 40.6437, lon: -8.6406, available: { E_BIKE: 0, E_SCOOTER: 0 } },
]
const ZONE= {
  id: 'z1',
  clientId: 'c1',
  name: 'Centro',
  area: { type: 'MultiPolygon', coordinates: [[[[-8.68, 40.62], [-8.62, 40.62], [-8.62, 40.66], [-8.68, 40.66], [-8.68, 40.62]]]] },
}
const VEHICLES= [{
  hubCode: 'HUB-01',
  hubName: 'Largo da Feira',
  distanceMetres: null,
  vehicles: [
    { code: 'EB-001', type: 'E_BIKE', batteryPercent: 87 },
    { code: 'EB-014', type: 'E_BIKE', batteryPercent: 41 },
    { code: 'ES-002', type: 'E_SCOOTER', batteryPercent: 63 },
  ],
}]
const ROUTES= [
  {
    endHubCode: 'HUB-02', endHubName: 'Estação', distanceMetres: 1900, climbMetres: 12, estimatedMinutes: 11,
    estimatedBatteryPercent: 5,
    pointsOfInterest: [{ name: 'Jardim do Rossio', kind: 'POI', lat: 40.6421, lon: -8.6479 }],
    path: [{ lat: 40.6405, lon: -8.6538 }, { lat: 40.6421, lon: -8.6479 }, { lat: 40.6437, lon: -8.6406 }],
  },
  {
    endHubCode: 'HUB-01', endHubName: 'Largo da Feira', distanceMetres: 4200, climbMetres: 30, estimatedMinutes: 24,
    estimatedBatteryPercent: 10,
    pointsOfInterest: [{ name: 'Miradouro da Ria', kind: 'VIEWPOINT', lat: 40.652, lon: -8.645 }],
    path: [{ lat: 40.6405, lon: -8.6538 }, { lat: 40.652, lon: -8.645 }, { lat: 40.6405, lon: -8.6538 }],
  },
]
const SHOTS= process.env.SHOTS ?? 'test-results/shots'

function json(route: Route, body: unknown, status= 200) {
  return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) })
}

async function fakeBackend(page: Page, options: { noPaymentMethod?: boolean; onTrip?: boolean; asked?: string[] }= {}) {
  let booking: unknown= null
  let paymentMethod= !options.noPaymentMethod
  let tripReads= 0
  let tripEnded= false
  let riding= options.onTrip ? 'EB-014' : null
  const charges: Record<string, unknown>[]= []
  await page.route(url => url.pathname.startsWith('/api/'), async route => {
    const request= route.request()
    const path= new URL(request.url()).pathname
    const key= `${request.method()} ${path}`
    switch (key) {
      case 'GET /api/auth/me': return route.fulfill({ status: 401 })
      case 'GET /api/clients': return route.fulfill({
        status: 200, contentType: 'application/json', body: '[]', headers: { 'Set-Cookie': 'XSRF-TOKEN=e2e; Path=/' },
      })
      case 'POST /api/auth/login': return json(route, EMMA)
      case 'GET /api/user/hubs/map': return json(route, HUBS)
      case 'GET /api/user/recurring-bookings': return json(route, [])
      case 'GET /api/user/zones': {
        const clientId= new URL(request.url()).searchParams.get('clientId')
        return json(route, clientId && clientId !== ZONE.clientId ? [] : [ZONE])
      }
      case 'GET /api/user/trips/current': {
        if (!riding || tripEnded) {
          return json(route, { message: 'You have no trip in progress.' }, 404)
        }
        tripReads+= 1
        return json(route, {
          id: 't1', vehicleCode: riding, status: 'ACTIVE', startHubCode: 'HUB-01',
          startedAt: new Date(Date.now() - 12 * 60_000).toISOString(), endHubCode: null, endedAt: null,
          billedMinutes: null, overtimeMinutes: null, pricePerMinute: null, overtimeRatePerMinute: null,
          normalAmount: null, overtimeAmount: null, finalAmount: null,
          vehiclePosition: { lat: 40.6418 + tripReads * 0.0004, lon: -8.6490 },
        })
      }
      case 'POST /api/user/trips': {
        riding= request.postDataJSON().vehicleCode
        booking= null
        return json(route, {
          id: 't1', vehicleCode: riding, status: 'ACTIVE', startHubCode: request.postDataJSON().hubCode,
          startedAt: new Date().toISOString(), endHubCode: null, endedAt: null, billedMinutes: null,
          overtimeMinutes: null, pricePerMinute: null, overtimeRatePerMinute: null, normalAmount: null,
          overtimeAmount: null, finalAmount: null, vehiclePosition: { lat: 40.6421, lon: -8.6479 },
        }, 201)
      }
      case 'POST /api/user/trips/current/end': {
        tripEnded= true
        const now= Date.now()
        charges.push({
          id: 'c1', kind: 'TRIP', tripId: 't1', bookingId: null, amount: 1.8, status: 'PENDING',
          createdAt: new Date(now).toISOString(), dueAt: new Date(now + 30 * 60_000).toISOString(),
        })
        return json(route, {
          id: 't1', vehicleCode: 'EB-014', status: 'ENDED', startHubCode: 'HUB-01', endHubCode: request.postDataJSON().hubCode,
          startedAt: new Date(now - 12 * 60_000).toISOString(), endedAt: new Date(now).toISOString(),
          billedMinutes: 12, overtimeMinutes: 0, pricePerMinute: 0.15, overtimeRatePerMinute: 0.4,
          normalAmount: 1.8, overtimeAmount: 0, finalAmount: 1.8,
        })
      }
      case 'POST /api/user/faults': return json(route, {
        id: 'k1', vehicleCode: 'EB-014', hubCode: 'HUB-01', faultCode: request.postDataJSON().faultCode,
        severity: request.postDataJSON().severity, status: 'OPEN', openedAt: new Date().toISOString(),
        slaDeadline: new Date(Date.now() + 24 * 3_600_000).toISOString(),
      }, 201)
      case 'GET /api/user/notifications': return json(route, [{
        id: 'n1', type: 'ZONE_EXIT', message: 'Saiu da zona permitida com o veículo EB-014.',
        createdAt: new Date(Date.now() - 3 * 3_600_000).toISOString(), readAt: null,
      }])
      case 'GET /api/user/charges': return json(route, charges)
      case 'POST /api/user/charges/c1/pay': {
        const paid= charges.splice(0, charges.length)[0]
        return json(route, { ...paid, status: 'PAID' })
      }
      case 'GET /api/user/payment-method':
        return paymentMethod
          ? json(route, { type: 'MB_WAY', label: 'MB WAY ••• 789', createdAt: new Date().toISOString() })
          : json(route, { message: 'No payment method registered.' }, 404)
      case 'PUT /api/user/payment-method':
        paymentMethod= true
        return json(route, { type: 'MB_WAY', label: 'MB WAY ••• 789', createdAt: new Date().toISOString() })
      case 'GET /api/user/bookings/current':
        return booking ? json(route, booking) : json(route, { message: 'You have no active booking.' }, 404)
      case 'GET /api/user/routes/scenic':
        options.asked?.push(new URL(request.url()).search)
        return json(route, ROUTES)
      case 'GET /api/user/routes/fastest':
        options.asked?.push(new URL(request.url()).search)
        return json(route, [ROUTES[0]])
      case 'GET /api/user/vehicles/search': return json(route, VEHICLES)
      case 'GET /api/user/vehicles/suggestions': return json(route, [{ ...VEHICLES[0], distanceMetres: 1180 }])
      case 'POST /api/user/bookings': {
        if (!paymentMethod) {
          return json(route, { message: 'Add a payment method before booking a vehicle.' }, 409)
        }
        const now= Date.now()
        booking= {
          id: 'b1', vehicleCode: request.postDataJSON().vehicleCode, hubCode: 'HUB-01', status: 'ACTIVE',
          startAt: new Date(now).toISOString(), holdUntil: new Date(now + 20 * 60_000).toISOString(),
        }
        return json(route, booking, 201)
      }
      case 'GET /api/user/trips': return json(route, { month: '2026-12', trips: [], noShowFees: [], tripCount: 0, tripsTotal: 0, noShowFeesTotal: 0, totalCharged: 0 })
      default: return json(route, { message: `No fake for ${key}` }, 404)
    }
  })
}

async function noSidewaysScroll(page: Page) {
  const overflow= await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth)
  expect(overflow).toBeLessThanOrEqual(0)
}

async function signIn(page: Page, shot?: string) {
  await page.goto('/')
  await expect(page.getByRole('heading', { name: 'Entrar' })).toBeVisible()
  await noSidewaysScroll(page)
  if (shot) {
    await page.screenshot({ path: shot })
  }
  await page.getByLabel('Email').fill('emma@turista.pt')
  await page.getByLabel('Palavra-passe').fill('correct-horse')
  await page.getByRole('button', { name: 'Entrar' }).click()
}

test('has no serious accessibility violations on the home screen', async ({ page }) => {
  await fakeBackend(page)
  await signIn(page)
  await expect(page.locator('main.user-home')).toBeVisible()
  const results= await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa']).analyze()
  const serious= results.violations.filter(violation => violation.impact === 'serious' || violation.impact === 'critical')
  expect(serious.flatMap(violation => violation.nodes.map(node => `${violation.id} [${violation.impact}] ${String(node.target[0])}`)), 'serious or critical accessibility violations').toEqual([])
})

test('a rider signs in, opens a hub, sees the batteries and books a bike', async ({ page }, info) => {
  await fakeBackend(page)
  await signIn(page, `${SHOTS}/${info.project.name}-1-login.png`)

  const hub= page.getByTitle('Largo da Feira: 3 veículos disponíveis (2 bicicletas, 1 trotinete)')
  await expect(hub).toBeVisible()
  await expect(page.getByTitle('Estação: 0 veículos disponíveis (0 bicicletas, 0 trotinetes)')).toBeVisible()
  await page.waitForTimeout(800)
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-2-map.png` })
  await noSidewaysScroll(page)

  await hub.click()
  await expect(page.getByRole('heading', { name: 'Largo da Feira' })).toBeVisible()
  const bike= page.getByRole('listitem').filter({ hasText: 'EB-001' })
  await expect(bike.getByText('87 %')).toBeVisible()
  await page.waitForTimeout(600)
  const pebble= await hub.boundingBox()
  const sheet= await page.locator('.sheet').boundingBox()
  expect(pebble && sheet).toBeTruthy()
  const pebbleCentre= { x: pebble!.x + pebble!.width / 2, y: pebble!.y + pebble!.height / 2 }
  const covered= pebbleCentre.x >= sheet!.x && pebbleCentre.x <= sheet!.x + sheet!.width
    && pebbleCentre.y >= sheet!.y && pebbleCentre.y <= sheet!.y + sheet!.height
  expect(covered).toBe(false)
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-3-hub.png` })
  await noSidewaysScroll(page)

  await bike.getByRole('button', { name: 'Reservar' }).click()
  await bike.getByRole('button', { name: 'Confirmar reserva' }).click()

  await expect(page.getByRole('heading', { name: 'Reserva do veículo EB-001' })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Começar viagem' })).toBeVisible()
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-4-booking.png` })
  await noSidewaysScroll(page)
})

test('an empty hub points to the nearest hub with vehicles', async ({ page }, info) => {
  await fakeBackend(page)
  await signIn(page)

  await page.getByTitle('Estação: 0 veículos disponíveis (0 bicicletas, 0 trotinetes)').click()
  await expect(page.getByText('Não há veículos disponíveis neste hub agora.')).toBeVisible()
  const nearby= page.locator('.hub-panel').getByRole('button', { name: /Largo da Feira/ })
  await expect(nearby).toContainText('1,2 km, 3 veículos')
  await page.waitForTimeout(600)
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-7-nearby.png` })
  await noSidewaysScroll(page)

  await nearby.click()
  await expect(page.getByRole('heading', { name: 'Largo da Feira' })).toBeVisible()
  await expect(page.getByRole('listitem').filter({ hasText: 'EB-001' })).toBeVisible()
})

test('the zone line and its legend show at any zoom', async ({ page }, info) => {
  await fakeBackend(page)
  await signIn(page)
  await expect(page.getByTitle('Largo da Feira: 3 veículos disponíveis (2 bicicletas, 1 trotinete)')).toBeVisible()
  await expect(page.getByText('Circule dentro da linha vermelha')).toBeVisible()

  for (let i= 0; i < 3; i++) {
    await page.getByTitle('Afastar').click()
    await page.waitForTimeout(400)
  }

  await expect(page.getByText('Circule dentro da linha vermelha')).toBeVisible()
  await expect(page.locator('path.leaflet-interactive, .leaflet-overlay-pane path').first()).toBeVisible()
  await page.waitForTimeout(800)
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-5-zones.png` })
})

test('the notices button is a bell at the top right, with no visible text', async ({ page }, info) => {
  await fakeBackend(page)
  await signIn(page)

  const notices= page.getByRole('button', { name: 'Avisos', exact: true })
  await expect(notices.locator('svg.bell-glyph')).toBeVisible()
  await expect(notices).toHaveText('')
  const bar= await page.locator('.top-bar').boundingBox()
  const box= await notices.boundingBox()
  expect(box!.x + box!.width).toBeGreaterThan(bar!.x + bar!.width - 24)
  expect(box!.width).toBeGreaterThanOrEqual(44)
  expect(box!.height).toBeGreaterThanOrEqual(44)
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-c-bell.png` })
})

test('the menu opens the side panel and closes with Escape', async ({ page }, info) => {
  await fakeBackend(page)
  await signIn(page)

  await page.getByRole('button', { name: 'Menu' }).click()
  const drawer= page.getByRole('dialog')
  await expect(drawer.getByRole('heading', { name: 'Menu' })).toBeVisible()
  await expect(drawer.getByRole('listitem')).toHaveText(['Perfil', 'Reservas', 'Reservas semanais', 'Histórico', 'Pagamentos', 'Definições'])
  await drawer.getByRole('button', { name: 'Reservas semanais', exact: true }).click()
  await expect(drawer.getByText('Ainda não tem reservas semanais.')).toBeVisible()
  await drawer.getByRole('button', { name: 'Voltar', exact: true }).click()
  await drawer.getByRole('button', { name: 'Histórico', exact: true }).click()
  await expect(drawer.getByText('Não fez viagens neste mês.')).toBeVisible()
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-6-history.png` })
  await noSidewaysScroll(page)

  await page.keyboard.press('Escape')
  await expect(drawer).toBeHidden()
  await expect(page.getByRole('button', { name: 'Menu' })).toBeFocused()
})

test('the role switch fills a demo account and signs in with it', async ({ page }, info) => {
  await fakeBackend(page)
  await page.goto('/')

  const roles= page.getByRole('group', { name: 'Entrar como' })
  await expect(roles).toBeVisible()
  await roles.getByText('Utilizador').click()
  await expect(page.getByLabel('Email')).toHaveValue('utilizador@demo.penedomove.pt')
  await expect(page.getByLabel('Palavra-passe')).toHaveValue('penedomove-demo')
  await page.waitForTimeout(300)
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-0-login-switch.png` })
  await noSidewaysScroll(page)

  const login= page.waitForRequest(request => request.url().endsWith('/api/auth/login'))
  await page.getByRole('button', { name: 'Entrar' }).click()
  expect((await login).postDataJSON()).toEqual({ email: 'utilizador@demo.penedomove.pt', password: 'penedomove-demo' })
  await expect(page.getByTitle('Largo da Feira: 3 veículos disponíveis (2 bicicletas, 1 trotinete)')).toBeVisible()
})

test('booking without a payment method asks for one in a dialog, then books', async ({ page }, info) => {
  await fakeBackend(page, { noPaymentMethod: true })
  await signIn(page)

  await page.getByTitle('Largo da Feira: 3 veículos disponíveis (2 bicicletas, 1 trotinete)').click()
  const bike= page.getByRole('listitem').filter({ hasText: 'EB-001' })
  await bike.getByRole('button', { name: 'Reservar' }).click()
  await bike.getByRole('button', { name: 'Confirmar reserva' }).click()

  const dialog= page.getByRole('dialog', { name: 'Adicionar método de pagamento' })
  await expect(dialog.getByText('Adicione um método de pagamento para reservar a bicicleta elétrica EB-001.')).toBeVisible()
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-8-payment-dialog.png` })
  await noSidewaysScroll(page)
  await dialog.getByText('MB WAY', { exact: true }).click()
  await dialog.getByLabel('Número de telemóvel').fill('912 345 789')
  await dialog.getByRole('button', { name: 'Guardar e reservar' }).click()

  await expect(dialog).toBeHidden()
  await expect(page.getByRole('heading', { name: 'Reserva do veículo EB-001' })).toBeVisible()
})

test('during a trip the map shows the rider\'s own vehicle moving', async ({ page }, info) => {
  await fakeBackend(page, { onTrip: true })
  await signIn(page)

  await expect(page.getByText('O seu veículo EB-014')).toBeVisible()
  const dot= page.locator('path.own-vehicle')
  const before= await dot.boundingBox()
  await page.waitForTimeout(5_600)
  const after= await dot.boundingBox()
  expect(after!.y).not.toBe(before!.y)
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-9-own-vehicle.png` })
  await noSidewaysScroll(page)
})

test('ending a trip offers to pay now, and paying settles the charge', async ({ page }, info) => {
  await fakeBackend(page, { onTrip: true })
  await signIn(page)

  await expect(page.getByRole('button', { name: 'Centrar em mim' })).toHaveCount(0)
  await page.getByRole('button', { name: 'Terminar viagem' }).click()
  await page.getByRole('button', { name: 'Terminar aqui' }).click()

  await expect(page.getByRole('heading', { name: /Viagem terminada no hub/ })).toBeVisible()
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-a-receipt-pay.png` })
  await noSidewaysScroll(page)
  await page.getByRole('button', { name: /Pagar\s1,80\s€/ }).click()

  await expect(page.getByText('Pagamento feito. Já pode reservar outra vez.')).toBeVisible()
  await expect(page.getByRole('button', { name: 'Avisos' })).toBeVisible()
  await page.getByRole('button', { name: 'Fechar' }).click()
  await expect(page.getByRole('heading', { name: /Viagem terminada no hub/ })).toBeHidden()
})

test('during a trip the rider reports a fault of the vehicle, and the receipt no longer offers it', async ({ page }, info) => {
  await fakeBackend(page, { onTrip: true })
  await signIn(page)

  await page.getByRole('button', { name: 'Reportar avaria' }).click()
  const form= page.getByRole('form', { name: 'Reportar avaria do EB-014' })
  await form.getByLabel('Tipo de avaria').selectOption('BRAKE')
  await form.getByLabel('Não dá para andar').check()
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-d-fault-form.png` })
  await noSidewaysScroll(page)
  const sent= page.waitForRequest(request => request.url().endsWith('/api/user/faults'))
  await form.getByRole('button', { name: 'Enviar reporte' }).click()

  expect((await sent).postDataJSON()).toEqual({ faultCode: 'BRAKE', severity: 'BLOCKING' })
  await expect(page.getByRole('status').filter({ hasText: 'Avaria reportada.' })).toBeVisible()
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-e-fault-sent.png` })
  await noSidewaysScroll(page)

  await page.getByRole('button', { name: 'Terminar viagem' }).click()
  await page.getByRole('button', { name: 'Terminar aqui' }).click()
  await expect(page.getByRole('heading', { name: /Viagem terminada no hub/ })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Reportar avaria' })).toHaveCount(0)
})

test('a rider sees the scenic routes of a bike on the map, then marks a destination for the fastest ones', async ({ page }, info) => {
  const asked: string[]= []
  await fakeBackend(page, { asked })
  await signIn(page)

  await page.getByTitle('Largo da Feira: 3 veículos disponíveis (2 bicicletas, 1 trotinete)').click()
  const bike= page.getByRole('listitem').filter({ hasText: 'EB-001' })
  await bike.getByRole('button', { name: 'Ver percursos' }).click()

  const panel= page.getByRole('region', { name: 'Percursos' })
  await expect(panel.getByText('Passa por Jardim do Rossio.')).toBeVisible()
  await expect(page.locator('.leaflet-overlay-pane path')).toHaveCount(1)
  await panel.getByRole('button', { name: /Até Estação/ }).click()
  await expect(panel.getByRole('button', { name: /Até Estação/ })).toHaveAttribute('aria-pressed', 'true')
  await expect(page.locator('.leaflet-overlay-pane path')).toHaveCount(4)
  expect(asked[0]).toBe('?vehicleCode=EB-001')
  await page.waitForTimeout(800)
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-r1-scenic.png` })
  await noSidewaysScroll(page)

  await panel.getByRole('button', { name: /Volta a este hub/ }).click()
  await expect(panel.getByRole('button', { name: /Volta a este hub/ })).toHaveAttribute('aria-pressed', 'true')

  await panel.getByLabel('Mais rápidos').check()
  await panel.getByRole('button', { name: 'Marcar destino no mapa' }).click()
  await expect(panel.getByRole('status')).toHaveText('Toque no mapa onde quer chegar.')
  const viewport= page.viewportSize()!
  await page.mouse.click(viewport.width - 60, 220)

  await expect(panel.getByRole('button', { name: 'Mudar destino' })).toBeVisible()
  await expect(panel.getByRole('button', { name: /Até Estação/ })).toBeVisible()
  expect(asked.at(-1)).toMatch(/^\?vehicleCode=EB-001&lat=40\.\d+&lon=-8\.\d+$/)
  await expect(page.getByText('Destino', { exact: true })).toBeVisible()
  await page.waitForTimeout(800)
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-r2-fastest.png` })
  await noSidewaysScroll(page)

  await panel.getByRole('button', { name: /Até Estação/ }).click()
  await panel.getByRole('button', { name: 'Voltar aos veículos' }).click()
  await expect(page.getByRole('heading', { name: 'Largo da Feira' })).toBeVisible()
  await expect(page.getByText('Destino', { exact: true })).toBeVisible()
  await bike.getByRole('button', { name: 'Limpar percurso' }).click()
  await expect(page.locator('.leaflet-overlay-pane path')).toHaveCount(1)
})

test('the chosen route stays on the map from the moment it is chosen until it is cleared', async ({ page }, info) => {
  await fakeBackend(page)
  await signIn(page)

  await page.getByTitle('Largo da Feira: 3 veículos disponíveis (2 bicicletas, 1 trotinete)').click()
  const bike= page.getByRole('listitem').filter({ hasText: 'EB-001' })
  await bike.getByRole('button', { name: 'Ver percursos' }).click()
  const panel= page.getByRole('region', { name: 'Percursos' })
  await panel.getByRole('button', { name: /Volta a este hub/ }).click()
  await page.waitForTimeout(800)
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-r3-chosen.png` })
  await panel.getByRole('button', { name: 'Continuar com este percurso' }).click()

  const line= page.locator('.leaflet-overlay-pane path[stroke="#2B3A42"][fill="none"]')
  await expect(line).toHaveCount(1)
  await expect(bike).toContainText('Volta ao hub de partida, 4,2 km')
  await page.waitForTimeout(800)
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-r4-hub-with-route.png` })
  await noSidewaysScroll(page)
  await page.getByRole('button', { name: 'Fechar' }).click()
  await expect(line).toHaveCount(1)
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-r5-map-with-route.png` })
  await noSidewaysScroll(page)
  await page.getByRole('button', { name: 'Reservar ou usar agora' }).click()
  await bike.getByRole('button', { name: 'Reservar' }).click()
  await bike.getByRole('button', { name: 'Confirmar reserva' }).click()
  const card= page.getByRole('region', { name: 'Percurso escolhido' })
  await expect(card).toContainText('Volta ao hub de partida, 4,2 km')
  await expect(line).toHaveCount(1)

  await page.getByRole('button', { name: 'Começar viagem' }).click()
  await expect(page.getByRole('heading', { name: 'Em viagem com EB-001' })).toBeVisible()
  await expect(page.getByText('O seu veículo EB-001')).toBeVisible()
  await expect(line).toHaveCount(1)
  await page.waitForTimeout(800)
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-r6-trip-route.png` })
  await noSidewaysScroll(page)

  await card.getByRole('button', { name: 'Limpar percurso' }).click()
  await expect(card).toBeHidden()
  await expect(line).toHaveCount(0)
})

test('paying later leaves the charge in the notices panel on the right until it is paid', async ({ page }, info) => {
  await fakeBackend(page, { onTrip: true })
  await signIn(page)

  await page.getByRole('button', { name: 'Terminar viagem' }).click()
  await page.getByRole('button', { name: 'Terminar aqui' }).click()
  await page.getByRole('button', { name: 'Pagar mais tarde' }).click()

  await expect(page.getByText('Pode pagar mais tarde em Avisos.')).toBeVisible()
  const notices= page.getByRole('button', { name: 'Avisos, 1 por pagar' })
  await expect(notices).toBeVisible()
  const bar= await page.locator('.top-bar').boundingBox()
  const button= await notices.boundingBox()
  expect(button!.x + button!.width).toBeGreaterThan(bar!.x + bar!.width - 24)

  await notices.click()
  const panel= page.getByRole('dialog', { name: 'Avisos' })
  await expect(panel.getByRole('heading', { name: 'Por pagar' })).toBeVisible()
  await expect(panel.getByText('Viagem terminada')).toBeVisible()
  await expect(panel.getByText(/Até pagar, não pode reservar/)).toBeVisible()
  const drawer= await panel.boundingBox()
  const viewport= page.viewportSize()!
  expect(drawer!.x + drawer!.width).toBeGreaterThanOrEqual(viewport.width - 1)
  await page.waitForTimeout(400)
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-b-notices-owed.png` })
  await noSidewaysScroll(page)

  await panel.getByRole('button', { name: /Pagar\s1,80\s€/ }).click()
  await expect(panel.getByText('Não tem pagamentos em falta.')).toBeVisible()

  await page.keyboard.press('Escape')
  await expect(panel).toBeHidden()
  await expect(page.getByRole('button', { name: 'Avisos', exact: true })).toBeFocused()
})
