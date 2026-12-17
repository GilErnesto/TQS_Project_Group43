import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import type {
  Account, AdminClosedTicket, AdminHub, ChargedTrip, ClientDetails, FleetVehicle, HubChange, RoleChange, TicketView,
  VehicleHistoryEntry, Zone, ZoneAlertView,
} from '../api/types'
import { inPortuguese } from '../api/messages'
import { fakeServer } from '../test/http'
import { AdminRoutes } from './AdminHome'
import { ringOf } from './zoneDrawing'

const ME: Account= { id: 'me', name: 'Rui Admin', email: 'rui@penedomove.test', role: 'ADMIN', clientId: null, status: 'ACTIVE' }

const MUNICIPALITY: ClientDetails= {
  id: 'c1', name: 'Demo Municipality', type: 'MUNICIPALITY',
  slaAvailabilityTargetPct: 95, slaTicketTargetPct: 90, commissionPct: 10,
}
const TOURISM: ClientDetails= {
  id: 'c2', name: 'Demo Tourism Company', type: 'TOURISM_COMPANY',
  slaAvailabilityTargetPct: 90, slaTicketTargetPct: 90, commissionPct: 12.5,
}

const HUBS: AdminHub[]= [
  { code: 'HUB-01', clientId: 'c1', name: 'Praça', location: { lat: 41.5, lon: -7.64 }, capacity: 60, vehicles: 50 },
  { code: 'HUB-02', clientId: 'c1', name: 'Estação', location: { lat: 41.51, lon: -7.65 }, capacity: 10, vehicles: 10 },
  { code: 'HUB-07', clientId: 'c2', name: 'Miradouro', location: { lat: 41.52, lon: -7.66 }, capacity: 20, vehicles: 2 },
]

const FLEET: FleetVehicle[]= [
  {
    code: 'EB-001', type: 'E_BIKE', model: 'Urban 2', state: 'AVAILABLE', batteryPercent: 87, hubCode: 'HUB-01',
    clientId: 'c1', clientName: 'Demo Municipality', lastReadingAt: '2026-12-09T10:00:00Z', telemetryOverdue: false,
    position: { lat: 41.5006, lon: -7.6447 },
  },
  {
    code: 'EB-002', type: 'E_BIKE', model: 'Urban 2', state: 'MAINTENANCE', batteryPercent: 40, hubCode: 'HUB-01',
    clientId: 'c1', clientName: 'Demo Municipality', lastReadingAt: '2026-12-09T08:00:00Z', telemetryOverdue: true,
    position: null,
  },
  {
    code: 'ES-003', type: 'E_SCOOTER', model: 'Step', state: 'IN_USE', batteryPercent: 63, hubCode: null,
    clientId: 'c2', clientName: 'Demo Tourism Company', lastReadingAt: '2026-12-09T10:01:00Z', telemetryOverdue: false,
    position: { lat: 41.5031, lon: -7.6412 },
  },
]

const HISTORY: VehicleHistoryEntry[]= [
  { from: 'AVAILABLE', to: 'MAINTENANCE', hubCode: 'HUB-01', cause: 'MANUAL', changedBy: 'rui@penedomove.test', changedAt: '2026-12-08T09:00:00Z' },
  { from: 'UNAVAILABLE', to: 'AVAILABLE', hubCode: 'HUB-01', cause: 'TELEMETRY', changedBy: null, changedAt: '2026-12-01T09:00:00Z' },
]

function show(path: string) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/admin/*" element={<AdminRoutes me={ME} />} />
      </Routes>
    </MemoryRouter>,
  )
}

beforeEach(() => {
  document.cookie= 'XSRF-TOKEN=t; path=/'
})
afterEach(() => vi.unstubAllGlobals())

describe('messages', () => {
  test('admin errors read in Portuguese', () => {
    expect(inPortuguese('A vehicle cannot go from IN_USE to AVAILABLE by hand'))
      .toBe('Um veículo em viagem não pode passar a disponível à mão.')
    expect(inPortuguese('A RESERVED vehicle cannot be moved')).toBe('Um veículo reservado não pode mudar de hub.')
    expect(inPortuguese('The email ana@org.test is already registered')).toBe('O email ana@org.test já tem conta.')
  })
})

describe('zone drawing', () => {
  test('points become a closed ring of lon, lat pairs', () => {
    expect(ringOf([{ lat: 1, lon: 2 }, { lat: 3, lon: 4 }, { lat: 5, lon: 6 }]))
      .toEqual([[2, 1], [4, 3], [6, 5], [2, 1]])
  })
})

describe('clients', () => {
  test('every client is a box with its terms, hubs and vehicles', async () => {
    fakeServer({
      'GET /api/admin/clients': { body: [MUNICIPALITY, TOURISM] },
      'GET /api/admin/hubs': { body: HUBS },
    })
    show('/admin')

    const box= await screen.findByRole('link', { name: /Demo Municipality/ })
    expect(box).toHaveAttribute('href', '/admin/clientes/c1')
    expect(box).toHaveTextContent('Município')
    expect(box).toHaveTextContent('2 hubs, 60 veículos nos hubs')
    expect(box).toHaveTextContent('Disponibilidade95 %')
    expect(box).toHaveTextContent('Comissão10 %')
    expect(screen.getByRole('link', { name: /Demo Tourism Company/ })).toHaveTextContent('Comissão12,5 %')
  })

  test('with no clients the admin is asked to add the first', async () => {
    fakeServer({ 'GET /api/admin/clients': { body: [] }, 'GET /api/admin/hubs': { body: [] } })
    show('/admin')

    expect(await screen.findByText('Ainda não há clientes. Adicione o primeiro para lhe dar hubs e veículos.')).toBeInTheDocument()
  })

  test('a new client is created with every term and then opened', async () => {
    const user= userEvent.setup()
    const { calls }= fakeServer({
      'GET /api/admin/clients': { body: [] },
      'GET /api/admin/hubs': { body: [] },
      'POST /api/admin/clients': { status: 201, body: { ...TOURISM, id: 'c9', name: 'Junta de Soutelo' } },
      'GET /api/admin/clients/c9': { body: { ...TOURISM, id: 'c9', name: 'Junta de Soutelo' } },
      'GET /api/admin/client-changes': { body: [] },
      'GET /api/admin/vehicles': { body: [] },
    })
    show('/admin')

    await user.click(await screen.findByRole('button', { name: 'Adicionar cliente' }))
    await user.type(screen.getByLabelText('Nome'), 'Junta de Soutelo')
    await user.click(screen.getByLabelText('Junta de freguesia'))
    await user.type(screen.getByLabelText(/Meta de disponibilidade/), '92,5')
    await user.type(screen.getByLabelText(/Meta de tickets no prazo/), '90')
    await user.type(screen.getByLabelText(/Comissão/), '8')
    await user.click(screen.getByRole('button', { name: 'Criar cliente' }))

    expect(await screen.findByRole('heading', { name: 'Junta de Soutelo', level: 2 })).toBeInTheDocument()
    expect(calls.find(call => call.method === 'POST')?.body).toEqual({
      name: 'Junta de Soutelo', type: 'PARISH_COUNCIL', slaAvailabilityTargetPct: 92.5, slaTicketTargetPct: 90, commissionPct: 8,
    })
  })
})

describe('one client', () => {
  function clientServer(extra: Record<string, unknown>= {}) {
    return fakeServer({
      'GET /api/admin/clients/c1': { body: MUNICIPALITY },
      'GET /api/admin/clients': { body: [MUNICIPALITY, TOURISM] },
      'GET /api/admin/hubs': { body: HUBS.filter(hub => hub.clientId === 'c1') },
      'GET /api/admin/vehicles': { body: FLEET.filter(vehicle => vehicle.clientId === 'c1') },
      'GET /api/admin/client-changes': {
        body: [{ clientId: 'c1', action: 'UPDATED', before: { ...MUNICIPALITY, commissionPct: 8 }, after: MUNICIPALITY,
          changedBy: 'rui@penedomove.test', changedAt: '2026-12-08T09:00:00Z' }],
      },
      ...extra,
    } as Parameters<typeof fakeServer>[0])
  }

  test('shows the hubs with their room and the vehicles of the client', async () => {
    clientServer()
    show('/admin/clientes/c1')

    const hubs= await screen.findByRole('region', { name: 'Hubs' })
    expect(await within(hubs).findByText('Praça')).toBeInTheDocument()
    expect(within(hubs).getByText('50 de 60 lugares')).toBeInTheDocument()
    expect(within(hubs).getByText('Cheio')).toBeInTheDocument()
    const vehicles= screen.getByRole('region', { name: 'Veículos' })
    expect(await within(vehicles).findByRole('link', { name: /EB-002/ })).toHaveAttribute('href', '/admin/frota/EB-002')
  })

  test('each hub shows its own change log when opened', async () => {
    const user= userEvent.setup()
    const place= { lat: 41.5006, lon: -7.6447 }
    const changes: HubChange[]= [
      { hubCode: 'HUB-01', action: 'UPDATED', before: { name: 'Praça', location: place, capacity: 40 },
        after: { name: 'Praça', location: place, capacity: 60 }, changedBy: 'rui@penedomove.test', changedAt: '2026-12-08T10:00:00Z' },
      { hubCode: 'HUB-01', action: 'CREATED', before: null, after: { name: 'Praça', location: place, capacity: 40 },
        changedBy: 'rui@penedomove.test', changedAt: '2026-12-01T10:00:00Z' },
    ]
    const { calls }= clientServer({ 'GET /api/admin/hub-changes': { body: changes } })
    show('/admin/clientes/c1')

    const hubs= await screen.findByRole('region', { name: 'Hubs' })
    expect(calls.some(call => call.path.startsWith('/api/admin/hub-changes'))).toBe(false)
    await user.click(await within(hubs).findByText('Histórico de HUB-01'))

    expect(await within(hubs).findByText('Lugares: 40 para 60')).toBeInTheDocument()
    expect(within(hubs).getByText('Criado')).toBeInTheDocument()
    expect(calls.some(call => call.path === '/api/admin/hub-changes?hubCode=HUB-01')).toBe(true)
  })

  test('the terms are edited and saved in full', async () => {
    const user= userEvent.setup()
    const { calls }= clientServer({ 'PUT /api/admin/clients/c1': { body: { ...MUNICIPALITY, commissionPct: 11 } } })
    show('/admin/clientes/c1')

    await user.click(await screen.findByRole('button', { name: 'Editar termos' }))
    const commission= screen.getByLabelText(/Comissão/)
    await user.clear(commission)
    await user.type(commission, '11')
    await user.click(screen.getByRole('button', { name: 'Guardar termos' }))

    expect(await screen.findByText('Termos guardados.')).toBeInTheDocument()
    expect(calls.find(call => call.method === 'PUT')?.body).toEqual({
      name: 'Demo Municipality', type: 'MUNICIPALITY', slaAvailabilityTargetPct: 95, slaTicketTargetPct: 90, commissionPct: 11,
    })
  })

  test('removing a client asks first and explains a refusal', async () => {
    const user= userEvent.setup()
    const { calls }= clientServer({
      'DELETE /api/admin/clients/c1': { status: 409, body: { message: 'The client still has hubs, vehicles or active bookings' } },
    })
    show('/admin/clientes/c1')

    await user.click(await screen.findByRole('button', { name: 'Remover cliente' }))
    expect(calls.some(call => call.method === 'DELETE')).toBe(false)
    await user.click(screen.getByRole('button', { name: 'Sim, remover Demo Municipality' }))

    expect(await screen.findByText('O cliente ainda tem hubs, veículos ou reservas ativas. Retire-os primeiro.')).toBeInTheDocument()
  })

  test('a hub is added with a typed location', async () => {
    const user= userEvent.setup()
    const { calls }= clientServer({
      'POST /api/admin/hubs': { status: 201, body: { code: 'HUB-09', clientId: 'c1', name: 'Mercado', location: { lat: 41.5, lon: -7.6 }, capacity: 8, vehicles: 0 } },
    })
    show('/admin/clientes/c1')

    await user.click(await screen.findByRole('button', { name: 'Adicionar hub' }))
    const form= screen.getByRole('form', { name: 'Novo hub' })
    await user.type(within(form).getByLabelText('Código'), 'hub-09')
    await user.type(within(form).getByLabelText('Nome'), 'Mercado')
    await user.type(within(form).getByLabelText('Latitude'), '41,5')
    await user.type(within(form).getByLabelText('Longitude'), '-7,6')
    await user.type(within(form).getByLabelText('Capacidade'), '8')
    await user.click(within(form).getByRole('button', { name: 'Criar hub' }))

    expect(await screen.findByText('Hub HUB-09 criado.')).toBeInTheDocument()
    expect(calls.find(call => call.method === 'POST')?.body).toEqual({
      code: 'HUB-09', clientId: 'c1', name: 'Mercado', location: { lat: 41.5, lon: -7.6 }, capacity: 8,
    })
  })

  test('a vehicle is registered at one of the client hubs with room', async () => {
    const user= userEvent.setup()
    const { calls }= clientServer({
      'POST /api/admin/vehicles': { status: 201, body: { code: 'EB-077', type: 'E_BIKE', model: 'Urban 3', clientId: 'c1', hubCode: 'HUB-01', state: 'UNAVAILABLE', batteryPercent: 0, lastReadingAt: null } },
    })
    show('/admin/clientes/c1')

    await user.click(await screen.findByRole('button', { name: 'Registar veículo' }))
    const form= screen.getByRole('form', { name: 'Novo veículo' })
    expect(within(form).queryByRole('option', { name: /HUB-02/ })).toBeNull()
    await user.type(within(form).getByLabelText('Código'), 'eb-077')
    await user.type(within(form).getByLabelText('Modelo'), 'Urban 3')
    await user.click(within(form).getByRole('button', { name: 'Registar' }))

    expect(await screen.findByText('EB-077 registado. Fica disponível quando enviar a primeira leitura com bateria.')).toBeInTheDocument()
    expect(calls.find(call => call.method === 'POST')?.body).toEqual({
      code: 'EB-077', type: 'E_BIKE', model: 'Urban 3', clientId: 'c1', hubCode: 'HUB-01',
    })
  })
})

describe('fleet', () => {
  test('filters by state and flags vehicles without recent telemetry', async () => {
    const user= userEvent.setup()
    const { calls }= fakeServer({
      'GET /api/admin/clients': { body: [MUNICIPALITY, TOURISM] },
      'GET /api/admin/vehicles': call => ({
        body: call.path.includes('state=MAINTENANCE') ? FLEET.filter(v => v.state === 'MAINTENANCE') : FLEET,
      }),
    })
    show('/admin/frota')

    expect(await screen.findByText('3 veículos')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /EB-002/ })).toHaveTextContent('Sem leitura recente')
    await user.click(screen.getByLabelText('Em manutenção'))

    expect(await screen.findByText('1 veículo')).toBeInTheDocument()
    expect(calls.at(-1)?.path).toBe('/api/admin/vehicles?state=MAINTENANCE')
  })

  test('the fleet refreshes itself every 5 seconds with the same filters', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    let battery= 63
    const { calls }= fakeServer({
      'GET /api/admin/clients': { body: [MUNICIPALITY, TOURISM] },
      'GET /api/admin/vehicles': () => ({
        body: FLEET.map(vehicle => vehicle.code === 'ES-003' ? { ...vehicle, batteryPercent: battery } : vehicle),
      }),
    })
    show('/admin/frota')
    expect(await screen.findByRole('link', { name: /ES-003/ })).toHaveTextContent('63 %')

    battery= 62
    await vi.advanceTimersByTimeAsync(5_000)

    await vi.waitFor(() => expect(screen.getByRole('link', { name: /ES-003/ })).toHaveTextContent('62 %'))
    expect(calls.filter(call => call.path === '/api/admin/vehicles').length).toBeGreaterThanOrEqual(2)
    expect(screen.getByText('3 veículos')).toBeInTheDocument()
    vi.useRealTimers()
  })

  function registered(vehicle: FleetVehicle) {
    const { code, type, model, clientId, hubCode, state, batteryPercent, lastReadingAt }= vehicle
    return { code, type, model, clientId, hubCode, state, batteryPercent, lastReadingAt }
  }

  test('a vehicle in maintenance offers only the moves its state allows', async () => {
    const user= userEvent.setup()
    const { calls }= fakeServer({
      'GET /api/admin/vehicles/EB-002': { body: registered(FLEET[1]) },
      'GET /api/admin/clients': { body: [MUNICIPALITY, TOURISM] },
      'GET /api/admin/vehicles/EB-002/history': { body: HISTORY },
      'GET /api/admin/hubs': { body: HUBS },
      'POST /api/admin/vehicles/EB-002/state': { body: { ...FLEET[1], state: 'AVAILABLE' } },
    })
    show('/admin/frota/EB-002')

    expect(await screen.findByRole('heading', { name: 'EB-002', level: 2 })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Pôr em manutenção' })).toBeNull()
    expect(await screen.findByText('À mão, por rui@penedomove.test')).toBeInTheDocument()
    expect(screen.getByText('Telemetria')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Tirar da manutenção' }))

    expect(await screen.findByText('EB-002 está disponível.')).toBeInTheDocument()
    expect(calls.find(call => call.method === 'POST')?.body).toEqual({ state: 'AVAILABLE' })
  })

  test('moving offers only hubs of the same client that have room', async () => {
    const user= userEvent.setup()
    const cais: AdminHub= { code: 'HUB-03', clientId: 'c1', name: 'Cais', location: { lat: 41.49, lon: -7.63 }, capacity: 20, vehicles: 4 }
    const { calls }= fakeServer({
      'GET /api/admin/vehicles/EB-001': { body: registered(FLEET[0]) },
      'GET /api/admin/clients': { body: [MUNICIPALITY, TOURISM] },
      'GET /api/admin/vehicles/EB-001/history': { body: [] },
      'GET /api/admin/hubs': { body: [...HUBS, cais] },
      'POST /api/admin/vehicles/EB-001/move': { body: { ...FLEET[0], hubCode: 'HUB-03' } },
    })
    show('/admin/frota/EB-001')

    const hub= await screen.findByLabelText('Hub de destino')
    expect(within(hub).queryByRole('option', { name: /HUB-01/ })).toBeNull()
    expect(within(hub).queryByRole('option', { name: /HUB-02/ })).toBeNull()
    expect(within(hub).queryByRole('option', { name: /HUB-07/ })).toBeNull()
    expect(within(hub).getByRole('option', { name: /HUB-03/ })).toBeInTheDocument()
    await user.selectOptions(hub, 'HUB-03')
    expect(screen.queryByText(/é de outro cliente/)).toBeNull()
    await user.click(screen.getByRole('button', { name: 'Mudar de hub' }))

    expect(await screen.findByText('EB-001 está agora em HUB-03.')).toBeInTheDocument()
    expect(calls.find(call => call.method === 'POST')?.body).toEqual({ hubCode: 'HUB-03' })
  })

  test('retiring asks first because it cannot be undone', async () => {
    const user= userEvent.setup()
    const { calls }= fakeServer({
      'GET /api/admin/vehicles/EB-001': { body: registered(FLEET[0]) },
      'GET /api/admin/clients': { body: [MUNICIPALITY, TOURISM] },
      'GET /api/admin/vehicles/EB-001/history': { body: [] },
      'GET /api/admin/hubs': { body: HUBS },
      'POST /api/admin/vehicles/EB-001/retire': { body: { ...FLEET[0], state: 'RETIRED' } },
    })
    show('/admin/frota/EB-001')

    await user.click(await screen.findByRole('button', { name: 'Retirar da frota' }))
    expect(calls.some(call => call.method === 'POST')).toBe(false)
    await user.click(screen.getByRole('button', { name: 'Sim, retirar EB-001' }))

    expect(await screen.findByText('EB-001 saiu da frota.')).toBeInTheDocument()
  })
})

describe('accounts', () => {
  const ACCOUNTS: Account[]= [
    { id: 'a1', name: 'Carlos Antunes', email: 'carlos@org.test', role: 'CLIENT_MANAGER', clientId: 'c1', status: 'ACTIVE' },
    { id: 'me', name: 'Rui Admin', email: 'rui@penedomove.test', role: 'ADMIN', clientId: null, status: 'ACTIVE' },
    { id: 'a3', name: 'Sofia Reis', email: 'sofia@org.test', role: 'TECHNICIAN', clientId: null, status: 'PENDING_PASSWORD' },
  ]
  const CHANGES: RoleChange[]= [{ accountId: 'a3', from: 'USER', to: 'TECHNICIAN', author: 'rui@penedomove.test', at: '2026-12-08T09:00:00Z' }]

  function accountServer(extra: Record<string, unknown>= {}) {
    return fakeServer({
      'GET /api/admin/accounts': call => ({
        body: call.path.includes('role=TECHNICIAN') ? ACCOUNTS.filter(a => a.role === 'TECHNICIAN') : ACCOUNTS,
      }),
      'GET /api/admin/clients': { body: [MUNICIPALITY, TOURISM] },
      'GET /api/admin/role-changes': { body: CHANGES },
      ...extra,
    } as Parameters<typeof fakeServer>[0])
  }

  test('lists accounts with role, client and status, and filters by role', async () => {
    const user= userEvent.setup()
    const { calls }= accountServer()
    show('/admin/contas')

    const carlos= await screen.findByRole('listitem', { name: 'Carlos Antunes' })
    expect(carlos).toHaveTextContent('Gestor de cliente, Demo Municipality')
    expect(screen.getByRole('listitem', { name: 'Sofia Reis' })).toHaveTextContent('À espera de palavra-passe')
    await user.click(screen.getByLabelText('Técnicos'))

    expect(await screen.findByText('1 conta')).toBeInTheDocument()
    expect(calls.at(-1)?.path).toBe('/api/admin/accounts?role=TECHNICIAN')
  })

  test('a technician account is created without a client', async () => {
    const user= userEvent.setup()
    const { calls }= accountServer({
      'POST /api/admin/accounts': { status: 201, body: { id: 'a9', name: 'Luís Matos', email: 'luis@org.test', role: 'TECHNICIAN', clientId: null, status: 'PENDING_PASSWORD' } },
    })
    show('/admin/contas')

    await user.click(await screen.findByRole('button', { name: 'Criar conta' }))
    const form= screen.getByRole('form', { name: 'Nova conta' })
    await user.type(within(form).getByLabelText('Nome'), 'Luís Matos')
    await user.type(within(form).getByLabelText('Email'), 'luis@org.test')
    await user.click(within(form).getByLabelText('Técnico'))
    expect(within(form).queryByLabelText('Cliente')).toBeNull()
    await user.click(within(form).getByRole('button', { name: 'Criar conta e enviar email' }))

    expect(await screen.findByText('Conta criada. Luís Matos recebe um email para definir a palavra-passe.')).toBeInTheDocument()
    expect(calls.find(call => call.method === 'POST')?.body).toEqual({ name: 'Luís Matos', email: 'luis@org.test', role: 'TECHNICIAN' })
  })

  test('the link of the email sent to a new account is shown after it is created', async () => {
    const user= userEvent.setup()
    const link= 'http://localhost:5173/set-password?token=abc_DEF-123'
    const { calls }= accountServer({
      'POST /api/admin/accounts': { status: 201, body: { id: 'a9', name: 'Luís Matos', email: 'luis@org.test', role: 'TECHNICIAN', clientId: null, status: 'PENDING_PASSWORD' } },
      'GET /api/admin/sent-emails': { body: [{ to: 'luis@org.test', subject: 'Set your PenedoMove password', body: `Set your password: ${link}`, link }] },
    })
    show('/admin/contas')

    await user.click(await screen.findByRole('button', { name: 'Criar conta' }))
    const form= screen.getByRole('form', { name: 'Nova conta' })
    await user.type(within(form).getByLabelText('Nome'), 'Luís Matos')
    await user.type(within(form).getByLabelText('Email'), 'luis@org.test')
    await user.click(within(form).getByLabelText('Técnico'))
    await user.click(within(form).getByRole('button', { name: 'Criar conta e enviar email' }))

    expect(await screen.findByLabelText('Ligação')).toHaveValue(link)
    expect(screen.getByRole('link', { name: 'Abrir ligação' })).toHaveAttribute('href', link)
    expect(calls.some(call => call.path === '/api/admin/sent-emails?to=luis%40org.test')).toBe(true)
  })

  test('a role is changed and an account is deactivated, but never the admin own', async () => {
    const user= userEvent.setup()
    const { calls }= accountServer({
      'PUT /api/admin/accounts/a3/role': { body: { id: 'a3', name: 'Sofia Reis', email: 'sofia@org.test', role: 'USER', clientId: null, status: 'PENDING_PASSWORD' } },
      'POST /api/admin/accounts/a1/deactivate': { body: { id: 'a1', name: 'Carlos Antunes', email: 'carlos@org.test', role: 'CLIENT_MANAGER', clientId: 'c1', status: 'DEACTIVATED' } },
    })
    show('/admin/contas')

    const mine= await screen.findByRole('listitem', { name: 'Rui Admin' })
    expect(within(mine).getByText('A sua conta')).toBeInTheDocument()
    expect(within(mine).queryByRole('button')).toBeNull()

    const sofia= screen.getByRole('listitem', { name: 'Sofia Reis' })
    await user.selectOptions(within(sofia).getByLabelText('Papel de Sofia Reis'), 'USER')
    await user.click(within(sofia).getByRole('button', { name: 'Mudar papel' }))
    expect(await screen.findByText('Sofia Reis passou a Utilizador.')).toBeInTheDocument()
    expect(calls.find(call => call.method === 'PUT')?.body).toEqual({ role: 'USER' })

    const carlos= screen.getByRole('listitem', { name: 'Carlos Antunes' })
    await user.click(within(carlos).getByRole('button', { name: 'Desativar' }))
    await user.click(within(carlos).getByRole('button', { name: 'Sim, desativar Carlos Antunes' }))
    expect(await screen.findByText('A conta de Carlos Antunes foi desativada e as sessões abertas terminaram.')).toBeInTheDocument()
  })
})

describe('tickets', () => {
  const TICKETS: TicketView[]= [
    {
      id: 't1', vehicleCode: 'EB-002', hubCode: 'HUB-01', clientName: 'Demo Municipality', faultCode: 'BRAKE', severity: 'BLOCKING',
      status: 'ASSIGNED', openedAt: '2026-12-08T09:00:00Z', slaDeadline: '2026-12-09T09:00:00Z', timeLeft: -90, urgency: 'OVERDUE',
      assignee: { id: 'tech1', name: 'Sofia Reis' },
    },
  ]

  test('filters by urgency and reassigns to another technician', async () => {
    const user= userEvent.setup()
    const { calls }= fakeServer({
      'GET /api/admin/tickets': { body: TICKETS },
      'GET /api/admin/technicians': { body: [{ id: 'tech1', name: 'Sofia Reis' }, { id: 'tech2', name: 'Luís Matos' }] },
      'PUT /api/admin/tickets/t1/assignee': { body: { ...TICKETS[0], assignee: { id: 'tech2', name: 'Luís Matos' } } },
    })
    show('/admin/tickets')

    const row= await screen.findByRole('listitem', { name: 'EB-002' })
    expect(row).toHaveTextContent('Atrasado há 1 h 30 min')
    expect(row).toHaveTextContent('Demo Municipality')
    const select= within(row).getByLabelText('Técnico para EB-002')
    expect(within(select).queryByRole('option', { name: 'Sofia Reis' })).toBeNull()
    await user.selectOptions(select, 'tech2')
    await user.click(within(row).getByRole('button', { name: 'Atribuir' }))

    expect(await screen.findByText('EB-002 está agora com Luís Matos.')).toBeInTheDocument()
    expect(calls.find(call => call.method === 'PUT')?.body).toEqual({ technicianId: 'tech2' })

    await user.click(screen.getByLabelText('Atrasados'))
    expect(calls.at(-1)?.path).toBe('/api/admin/tickets?urgency=OVERDUE')
  })

  test('a ticket due soon is marked with its time left', async () => {
    fakeServer({
      'GET /api/admin/tickets': { body: [{ ...TICKETS[0], id: 't2', vehicleCode: 'EB-003', timeLeft: 180, urgency: 'DUE_SOON', assignee: null }] },
      'GET /api/admin/technicians': { body: [] },
    })
    show('/admin/tickets')

    const row= await screen.findByRole('listitem', { name: 'EB-003' })
    expect(within(row).getByText('Faltam 3 h')).toHaveClass('due-soon')
    expect(within(row).getByText('Faltam 3 h')).not.toHaveClass('below')
  })

  const MARIA_TRIP: ChargedTrip= {
    id: 'trip1', user: { id: 'u1', name: 'Maria Silva' }, startedAt: '2026-12-05T08:00:00Z', endedAt: '2026-12-05T08:40:00Z',
  }
  const CLOSED: AdminClosedTicket= {
    id: 't9', vehicleCode: 'EB-005', hubCode: 'HUB-01', clientName: 'Demo Municipality', faultCode: 'BRAKE', severity: 'BLOCKING',
    openedAt: '2026-12-05T09:00:00Z', closedAt: '2026-12-05T20:00:00Z', closedWithinSla: true,
    repairNotes: 'Pastilhas trocadas', damageCause: 'Queda na rua', billing: 'FREE', chargedTrip: null,
  }

  function closedServer(billing: () => { status?: number; body?: unknown }) {
    let charged= false
    return fakeServer({
      'GET /api/admin/tickets': { body: TICKETS },
      'GET /api/admin/technicians': { body: [] },
      'GET /api/admin/closed-tickets': () => ({ body: [charged ? { ...CLOSED, billing: 'CHARGED', chargedTrip: MARIA_TRIP } : CLOSED] }),
      'PUT /api/admin/tickets/t9/billing': () => {
        const reply= billing()
        charged= reply.status === undefined
        return reply
      },
    })
  }

  test('a closed repair is charged to the rider of the last trip after confirming', async () => {
    const user= userEvent.setup()
    const { calls }= closedServer(() => ({ body: { ticketId: 't9', vehicleCode: 'EB-005', billing: 'CHARGED', chargedTrip: MARIA_TRIP } }))
    show('/admin/tickets')

    await user.click(await screen.findByLabelText('Fechados'))
    const row= await screen.findByRole('listitem', { name: 'EB-005' })
    expect(row).toHaveTextContent('Fechado no prazo')
    expect(row).toHaveTextContent('Queda na rua')
    expect(row).toHaveTextContent('Pastilhas trocadas')
    expect(row).toHaveTextContent('Reparação gratuita')
    expect(screen.queryByLabelText('Atrasados')).toBeNull()

    await user.click(within(row).getByRole('button', { name: 'Cobrar ao último utilizador' }))
    await user.click(within(row).getByRole('button', { name: 'Sim, cobrar a reparação' }))

    expect(await screen.findByText('Reparação de EB-005 cobrada a Maria Silva.')).toBeInTheDocument()
    expect(calls.find(call => call.method === 'PUT')?.body).toEqual({ billing: 'CHARGED' })
    expect(await screen.findByText('Cobrada a Maria Silva')).toBeInTheDocument()
  })

  test('a charge the vehicle history cannot support is explained', async () => {
    const user= userEvent.setup()
    closedServer(() => ({ status: 409, body: { message: 'The vehicle has no trip before this ticket, so the repair cannot be charged.' } }))
    show('/admin/tickets')

    await user.click(await screen.findByLabelText('Fechados'))
    const row= await screen.findByRole('listitem', { name: 'EB-005' })
    await user.click(within(row).getByRole('button', { name: 'Cobrar ao último utilizador' }))
    await user.click(within(row).getByRole('button', { name: 'Sim, cobrar a reparação' }))

    expect(await within(row).findByRole('alert')).toHaveTextContent('Este veículo não teve viagens antes do ticket')
    expect(row).toHaveTextContent('Reparação gratuita')
  })

  test('a charged repair can be made free again', async () => {
    const user= userEvent.setup()
    const { calls }= fakeServer({
      'GET /api/admin/tickets': { body: TICKETS },
      'GET /api/admin/technicians': { body: [] },
      'GET /api/admin/closed-tickets': { body: [{ ...CLOSED, billing: 'CHARGED', chargedTrip: MARIA_TRIP }] },
      'PUT /api/admin/tickets/t9/billing': { body: { ticketId: 't9', vehicleCode: 'EB-005', billing: 'FREE', chargedTrip: null } },
    })
    show('/admin/tickets')

    await user.click(await screen.findByLabelText('Fechados'))
    const row= await screen.findByRole('listitem', { name: 'EB-005' })
    await user.click(within(row).getByRole('button', { name: 'Tornar gratuita' }))

    expect(await screen.findByText('Reparação de EB-005 fica gratuita.')).toBeInTheDocument()
    expect(calls.find(call => call.method === 'PUT')?.body).toEqual({ billing: 'FREE' })
  })
})

describe('zones', () => {
  const ZONE: Zone= {
    id: 'z1', clientId: 'c1', name: 'Vila Pouca de Aguiar',
    area: { type: 'MultiPolygon', coordinates: [[[[-7.78, 41.4], [-7.5, 41.4], [-7.5, 41.6], [-7.78, 41.6], [-7.78, 41.4]]]] },
  }
  const ALERT: ZoneAlertView= {
    id: 'al1', vehicleCode: 'ES-003', userName: 'Marta Silva', userEmail: 'marta@example.com', zoneName: 'Vila Pouca de Aguiar',
    position: { lat: 41.7, lon: -7.6 }, readingAt: '2026-12-09T10:00:00Z', raisedAt: '2026-12-09T10:00:05Z',
    status: 'OPEN', closedAt: null, closeReason: null, closedBy: null,
  }

  function zoneServer(extra: Record<string, unknown>= {}) {
    return fakeServer({
      'GET /api/admin/zones': { body: [ZONE] },
      'GET /api/admin/clients': { body: [MUNICIPALITY, TOURISM] },
      'GET /api/admin/zone-alerts': { body: [ALERT] },
      ...extra,
    } as Parameters<typeof fakeServer>[0])
  }

  test('an open exit alert is closed by the admin', async () => {
    const user= userEvent.setup()
    zoneServer({ 'POST /api/admin/zone-alerts/al1/close': { body: { ...ALERT, status: 'CLOSED', closeReason: 'ADMIN' } } })
    show('/admin/zonas')

    const alert= await screen.findByRole('listitem', { name: 'ES-003' })
    expect(alert).toHaveTextContent('Marta Silva')
    expect(alert).toHaveTextContent('Saiu de Vila Pouca de Aguiar')
    await user.click(within(alert).getByRole('button', { name: 'Fechar alerta' }))

    expect(await screen.findByText('Alerta de ES-003 fechado. Só abre outro se o veículo voltar à zona e sair de novo.')).toBeInTheDocument()
  })

  test('a zone is created from typed coordinates as a closed polygon', async () => {
    const user= userEvent.setup()
    const { calls }= zoneServer({ 'POST /api/admin/zones': { status: 201, body: { ...ZONE, id: 'z2', name: 'Centro' } } })
    show('/admin/zonas')

    await user.click(await screen.findByRole('button', { name: 'Nova zona' }))
    const form= screen.getByRole('form', { name: 'Nova zona' })
    await user.type(within(form).getByLabelText('Nome'), 'Centro')
    await user.click(within(form).getByText('Escrever as coordenadas'))
    await user.type(within(form).getByLabelText(/Pontos/), '41.50, -7.65{enter}41.50, -7.63{enter}41.52, -7.63')
    expect(within(form).getByText('3 pontos marcados')).toBeInTheDocument()
    await user.click(within(form).getByRole('button', { name: 'Criar zona' }))

    expect(await screen.findByText('Zona Centro criada.')).toBeInTheDocument()
    expect(calls.find(call => call.method === 'POST')?.body).toEqual({
      clientId: 'c1', name: 'Centro',
      area: { type: 'Polygon', coordinates: [[[-7.65, 41.5], [-7.63, 41.5], [-7.63, 41.52], [-7.65, 41.5]]] },
    })
  })

  test('removing a zone asks first', async () => {
    const user= userEvent.setup()
    const { calls }= zoneServer({ 'DELETE /api/admin/zones/z1': { status: 204 } })
    show('/admin/zonas')

    const zone= await screen.findByRole('listitem', { name: 'Vila Pouca de Aguiar' })
    expect(zone).toHaveTextContent('Demo Municipality')
    await user.click(within(zone).getByRole('button', { name: 'Remover' }))
    await user.click(within(zone).getByRole('button', { name: 'Sim, remover Vila Pouca de Aguiar' }))

    expect(await screen.findByText('Zona Vila Pouca de Aguiar removida.')).toBeInTheDocument()
    expect(calls.some(call => call.method === 'DELETE' && call.path === '/api/admin/zones/z1')).toBe(true)
  })
})
