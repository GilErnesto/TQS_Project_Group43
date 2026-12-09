import { expect, test, type Page, type Route } from '@playwright/test'

const EMMA= { id: 'a1', name: 'Emma Clarke', email: 'emma@turista.pt', role: 'USER', clientId: null, status: 'ACTIVE' }
const HUBS= [
  { code: 'HUB-01', name: 'Largo da Feira', lat: 40.6405, lon: -8.6538, available: { E_BIKE: 2, E_SCOOTER: 1 } },
  { code: 'HUB-02', name: 'Estação', lat: 40.6437, lon: -8.6406, available: { E_BIKE: 0, E_SCOOTER: 0 } },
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
const SHOTS= process.env.SHOTS ?? 'test-results/shots'

function json(route: Route, body: unknown, status= 200) {
  return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) })
}

async function fakeBackend(page: Page) {
  let booking: unknown= null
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
      case 'GET /api/user/zones': return json(route, [ZONE])
      case 'GET /api/user/trips/current': return json(route, { message: 'You have no trip in progress.' }, 404)
      case 'GET /api/user/bookings/current':
        return booking ? json(route, booking) : json(route, { message: 'You have no active booking.' }, 404)
      case 'GET /api/user/vehicles/search': return json(route, VEHICLES)
      case 'GET /api/user/vehicles/suggestions': return json(route, [{ ...VEHICLES[0], distanceMetres: 1180 }])
      case 'POST /api/user/bookings': {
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

test('a rider signs in, opens a hub, sees the batteries and books a bike', async ({ page }, info) => {
  await fakeBackend(page)
  await signIn(page, `${SHOTS}/${info.project.name}-1-login.png`)

  const hub= page.getByTitle('Largo da Feira: 3 veículos disponíveis')
  await expect(hub).toBeVisible()
  await expect(page.getByTitle('Estação: 0 veículos disponíveis')).toBeVisible()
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

  await page.getByTitle('Estação: 0 veículos disponíveis').click()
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

test('zooming out shows the zone line and its legend', async ({ page }, info) => {
  await fakeBackend(page)
  await signIn(page)
  await expect(page.getByTitle('Largo da Feira: 3 veículos disponíveis')).toBeVisible()
  await expect(page.getByText('Circule dentro da linha vermelha')).toBeHidden()

  for (let i= 0; i < 3; i++) {
    await page.getByTitle('Afastar').click()
    await page.waitForTimeout(400)
  }

  await expect(page.getByText('Circule dentro da linha vermelha')).toBeVisible()
  await expect(page.locator('path.leaflet-interactive, .leaflet-overlay-pane path').first()).toBeVisible()
  await page.waitForTimeout(800)
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-5-zones.png` })
})

test('the menu opens the side panel and closes with Escape', async ({ page }, info) => {
  await fakeBackend(page)
  await signIn(page)

  await page.getByRole('button', { name: 'Menu' }).click()
  const drawer= page.getByRole('dialog')
  await expect(drawer.getByRole('heading', { name: 'Menu' })).toBeVisible()
  await drawer.getByRole('button', { name: /Histórico/ }).click()
  await expect(drawer.getByText('Não fez viagens neste mês.')).toBeVisible()
  await page.screenshot({ path: `${SHOTS}/${info.project.name}-6-history.png` })
  await noSidewaysScroll(page)

  await page.keyboard.press('Escape')
  await expect(drawer).toBeHidden()
  await expect(page.getByRole('button', { name: 'Menu' })).toBeFocused()
})
