import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import type { Account, Booking, HubOnMap, SuggestedRoute, Trip } from '../api/types'
import { AuthContext } from '../auth/session'
import { fakeServer } from '../test/http'
import { UserHome } from './UserHome'

const ACCOUNT: Account= { id: 'a1', name: 'Emma', email: 'emma@example.com', role: 'USER', clientId: null, status: 'ACTIVE' }

const HUBS: HubOnMap[]= [
  { code: 'HUB-01', clientId: 'c1', name: 'Vila Pouca', lat: 41.5006, lon: -7.6447, available: { E_BIKE: 2, E_SCOOTER: 0 } },
  { code: 'HUB-02', clientId: 'c1', name: 'Pedras Salgadas', lat: 41.542, lon: -7.603, available: { E_BIKE: 0, E_SCOOTER: 0 } },
]

const VEHICLES= [{
  hubCode: 'HUB-01', hubName: 'Vila Pouca', distanceMetres: null,
  vehicles: [
    { code: 'EB-001', type: 'E_BIKE', batteryPercent: 87 },
    { code: 'EB-002', type: 'E_BIKE', batteryPercent: 99 },
  ],
}]

const ROUTE: SuggestedRoute= {
  endHubCode: 'HUB-02', endHubName: 'Pedras Salgadas', distanceMetres: 3200, climbMetres: 40, estimatedMinutes: 17,
  estimatedBatteryPercent: 9, pointsOfInterest: [],
  path: [{ lat: 41.5006, lon: -7.6447 }, { lat: 41.515, lon: -7.629 }, { lat: 41.542, lon: -7.603 }],
}

const TRIP: Trip= {
  id: 't1', vehicleCode: 'EB-001', status: 'ACTIVE', startHubCode: 'HUB-01', startedAt: new Date().toISOString(),
  endHubCode: null, endedAt: null, billedMinutes: null, overtimeMinutes: null, pricePerMinute: null,
  overtimeRatePerMinute: null, normalAmount: null, overtimeAmount: null, finalAmount: null,
}

const BOOKING: Booking= {
  id: 'b1', vehicleCode: 'EB-001', hubCode: 'HUB-01', status: 'ACTIVE', startAt: new Date().toISOString(),
  holdUntil: new Date(Date.now() + 20 * 60_000).toISOString(),
}

const TITLE= 'Percurso escolhido'
const LINE= 'path[stroke="#24402F"][fill="none"]'

function server(status: { trip?: Trip | null; booking?: Booking | null; vehicles?: () => unknown }= {}) {
  let trip= status.trip ?? null
  let booking= status.booking ?? null
  return fakeServer({
    'GET /api/user/hubs/map': { body: HUBS },
    'GET /api/user/zones': { body: [] },
    'GET /api/user/charges': { body: [] },
    'GET /api/user/vehicles/search': () => ({ body: status.vehicles?.() ?? VEHICLES }),
    'GET /api/user/routes/scenic': { body: [ROUTE] },
    'GET /api/user/trips/current': () => (trip ? { body: trip } : undefined),
    'GET /api/user/bookings/current': () => (booking ? { body: booking } : undefined),
    'POST /api/user/bookings': () => {
      booking= BOOKING
      return { status: 201, body: BOOKING }
    },
    'DELETE /api/user/bookings/current': () => {
      booking= null
      return { body: { bookingId: 'b1', vehicleCode: 'EB-001', cancelledAt: new Date().toISOString(), fee: 0 } }
    },
    'POST /api/user/trips': call => {
      booking= null
      trip= { ...TRIP, vehicleCode: (call.body as { vehicleCode: string }).vehicleCode }
      return { status: 201, body: trip }
    },
    'POST /api/user/trips/current/end': () => {
      trip= null
      return { body: { ...TRIP, status: 'ENDED', endHubCode: 'HUB-01', billedMinutes: 1, finalAmount: 0 } }
    },
  })
}

function home(logout= vi.fn()) {
  return render(
    <AuthContext.Provider value={{ account: ACCOUNT, loading: false, login: vi.fn(), logout }}>
      <MemoryRouter>
        <UserHome />
      </MemoryRouter>
    </AuthContext.Provider>,
  )
}

async function chooseRoute() {
  await userEvent.click(await screen.findByTitle(/^Vila Pouca:/))
  await press('EB-001', 'Ver percursos')
  await userEvent.click(await screen.findByRole('button', { name: /Até Pedras Salgadas/ }))
  await userEvent.click(screen.getByRole('button', { name: 'Voltar aos veículos' }))
}

async function row(code: string) {
  return (await screen.findByText(code, { selector: 'li *' })).closest('li')!
}

async function press(code: string, name: string) {
  await userEvent.click(within(await row(code)).getByRole('button', { name }))
}

beforeEach(() => {
  document.cookie= 'XSRF-TOKEN=t; path=/'
  localStorage.clear()
  // Leaflet must not be in the middle of a zoom animation when a test closes the page
  vi.stubGlobal('matchMedia', () => ({ matches: true }))
})
afterEach(() => {
  vi.unstubAllGlobals()
  localStorage.clear()
})

describe('the chosen route', () => {
  test('stays on the map through the booking, the trip and its end, until it is cleared', async () => {
    server()
    const { container }= home()
    await chooseRoute()
    expect(container.querySelector(LINE)).not.toBeNull()

    await press('EB-001', 'Reservar')
    await userEvent.click(screen.getByRole('button', { name: 'Confirmar reserva' }))
    expect(await screen.findByRole('region', { name: TITLE })).toHaveTextContent('Até Pedras Salgadas, 3,2 km')
    expect(container.querySelector(LINE)).not.toBeNull()

    await userEvent.click(screen.getByRole('button', { name: 'Começar viagem' }))
    await screen.findByRole('heading', { name: 'Em viagem com EB-001' })
    expect(screen.getByRole('region', { name: TITLE })).toBeInTheDocument()
    expect(container.querySelector(LINE)).not.toBeNull()

    await userEvent.click(screen.getByRole('button', { name: 'Terminar viagem' }))
    expect(screen.getByLabelText('Hub onde deixa o veículo')).toHaveValue('HUB-02')
    await userEvent.click(screen.getByRole('button', { name: 'Terminar aqui' }))
    await screen.findByRole('heading', { name: /Viagem terminada/ })
    expect(container.querySelector(LINE)).not.toBeNull()
    await userEvent.click(screen.getByRole('button', { name: 'Limpar percurso' }))
    expect(screen.queryByRole('region', { name: TITLE })).not.toBeInTheDocument()
    expect(container.querySelector(LINE)).toBeNull()
  })

  test('stays on the map when the rider leaves the routes and closes the hub, and leads back to its vehicle', async () => {
    server()
    const { container }= home()
    await chooseRoute()

    expect(await row('EB-001')).toHaveTextContent(/Percurso escolhido\s*Até Pedras Salgadas, 3,2 km/)
    expect(screen.getAllByRole('listitem')[0]).toHaveTextContent('EB-001')
    expect(within(await row('EB-002')).getByRole('button', { name: 'Ver percursos' })).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Fechar' }))
    expect(container.querySelector(LINE)).not.toBeNull()
    expect(screen.getByRole('region', { name: TITLE })).toHaveTextContent('Com o veículo EB-001')

    await userEvent.click(screen.getByRole('button', { name: 'Reservar ou usar agora' }))
    expect(await row('EB-001')).toHaveTextContent('Percurso escolhido')
  })

  test('looking at the routes of another vehicle does not lose it', async () => {
    server()
    const { container }= home()
    await chooseRoute()

    await press('EB-002', 'Ver percursos')
    expect(await screen.findByRole('button', { name: /Até Pedras Salgadas/ })).toHaveAttribute('aria-pressed', 'false')
    expect(container.querySelector(LINE)).not.toBeNull()
    await userEvent.click(screen.getByRole('button', { name: 'Voltar aos veículos' }))

    expect(container.querySelector(LINE)).not.toBeNull()
    await press('EB-001', 'Mudar percurso')
    expect(await screen.findByRole('button', { name: /Até Pedras Salgadas/ })).toHaveAttribute('aria-pressed', 'true')
  })

  test('can be cleared before booking', async () => {
    server()
    const { container }= home()
    await chooseRoute()

    await press('EB-001', 'Limpar percurso')

    expect(container.querySelector(LINE)).toBeNull()
    expect(within(await row('EB-001')).getByRole('button', { name: 'Ver percursos' })).toBeInTheDocument()
  })

  test('stays when the rider takes another vehicle, with a warning about its battery', async () => {
    server()
    const { container }= home()
    await chooseRoute()

    await press('EB-002', 'Usar agora')

    await screen.findByRole('heading', { name: 'Em viagem com EB-002' })
    expect(container.querySelector(LINE)).not.toBeNull()
    expect(screen.getByRole('region', { name: TITLE }))
      .toHaveTextContent('Foi calculado para o EB-001. Confirme se a bateria do EB-002 chega.')
  })

  test('stays when the booking is cancelled', async () => {
    server()
    const { container }= home()
    await chooseRoute()
    await press('EB-001', 'Reservar')
    await userEvent.click(screen.getByRole('button', { name: 'Confirmar reserva' }))

    await userEvent.click(await screen.findByRole('button', { name: 'Cancelar reserva' }))

    expect(await screen.findByText('Reserva cancelada sem custo.')).toBeInTheDocument()
    expect(container.querySelector(LINE)).not.toBeNull()
    expect(screen.getByRole('button', { name: 'Reservar ou usar agora' })).toBeInTheDocument()
  })

  test('tells the rider when its vehicle was taken by someone else', async () => {
    let taken= false
    server({ vehicles: () => (taken ? [{ ...VEHICLES[0], vehicles: [VEHICLES[0].vehicles[1]] }] : VEHICLES) })
    const { container }= home()
    await chooseRoute()
    await userEvent.click(screen.getByRole('button', { name: 'Fechar' }))
    taken= true

    await userEvent.click(screen.getByRole('button', { name: 'Reservar ou usar agora' }))

    expect(await screen.findByText('O veículo EB-001, do percurso que escolheu, já não está disponível neste hub. O percurso continua no mapa.')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Limpar percurso' }))
    expect(container.querySelector(LINE)).toBeNull()
  })

  test('is still there when the page is opened again during the trip', async () => {
    server()
    const first= home()
    await chooseRoute()
    await press('EB-001', 'Usar agora')
    await screen.findByRole('region', { name: TITLE })
    first.unmount()

    const { container }= home()

    expect(await screen.findByRole('region', { name: TITLE })).toBeInTheDocument()
    expect(container.querySelector(LINE)).not.toBeNull()
  })

  test('once cleared does not come back', async () => {
    server()
    const first= home()
    await chooseRoute()
    await press('EB-001', 'Usar agora')

    await userEvent.click(await screen.findByRole('button', { name: 'Limpar percurso' }))
    expect(first.container.querySelector(LINE)).toBeNull()
    first.unmount()
    home()

    await screen.findByRole('heading', { name: 'Em viagem com EB-001' })
    expect(screen.queryByRole('region', { name: TITLE })).not.toBeInTheDocument()
  })

  test.each(['not json', 'null', '{"vehicleCode":"EB-001","hubCode":"HUB-01"}', '{"vehicleCode":"EB-001","hubCode":"HUB-01","route":{}}'])(
    'saved as %s is ignored', async saved => {
      localStorage.setItem('penedomove.chosen-route', saved)
      server({ trip: TRIP })
      home()

      expect(await screen.findByRole('heading', { name: 'Em viagem com EB-001' })).toBeInTheDocument()
      expect(screen.queryByRole('region', { name: TITLE })).not.toBeInTheDocument()
    })

  test('is forgotten when the rider signs out', async () => {
    localStorage.setItem('penedomove.chosen-route', JSON.stringify({ vehicleCode: 'EB-001', hubCode: 'HUB-01', route: ROUTE }))
    server()
    const logout= vi.fn()
    home(logout)

    await userEvent.click(screen.getByRole('button', { name: 'Menu' }))
    await userEvent.click(screen.getByRole('button', { name: 'Definições' }))
    await userEvent.click(screen.getByRole('button', { name: /Sair|Terminar sessão/ }))

    await waitFor(() => expect(logout).toHaveBeenCalled())
    expect(localStorage.getItem('penedomove.chosen-route')).toBeNull()
  })
})
