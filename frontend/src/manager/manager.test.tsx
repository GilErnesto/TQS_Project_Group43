import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import type { ClientHub, ClientRevenue, ClientTicket, ClientVehicle, ResidentRequestView, SlaReport, UsageKpis } from '../api/types'
import { fakeServer } from '../test/http'
import { Fleet } from './Fleet'
import { Indicators } from './Indicators'
import { minutesText, percentOf, periodText } from './labels'
import { Residents } from './Residents'
import { Revenue } from './Revenue'
import { Tickets } from './Tickets'
import { Users } from './Users'

const TODAY= '2026-12-09'

const WEEK_USAGE: UsageKpis= {
  period: 'WEEK', from: '2026-12-07', to: '2026-12-13',
  total: { trips: 42, minutesInUse: 1100, utilizationRate: 0.0312 },
  byHub: [
    { hubCode: 'HUB-01', hubName: 'Praça', trips: 30, minutesInUse: 800, utilizationRate: 0.05 },
    { hubCode: 'HUB-02', hubName: 'Vila Alta', trips: 12, minutesInUse: 300, utilizationRate: 0.0125 },
  ],
  byVehicleType: [
    { vehicleType: 'E_BIKE', trips: 40, minutesInUse: 1050, utilizationRate: 0.04 },
    { vehicleType: 'E_SCOOTER', trips: 2, minutesInUse: 50, utilizationRate: 0.002 },
  ],
}

const WEEK_SLA: SlaReport= {
  period: 'WEEK', from: '2026-12-07', to: '2026-12-13',
  targets: { availabilityPct: 90, ticketsWithinSlaPct: 95 },
  hubs: [
    { hubCode: 'HUB-01', hubName: 'Praça', availabilityPct: 98.5, belowTarget: false, days: [] },
    {
      hubCode: 'HUB-02', hubName: 'Vila Alta', availabilityPct: 71, belowTarget: true,
      days: [
        { date: '2026-12-07', availabilityPct: 100, belowTarget: false },
        { date: '2026-12-08', availabilityPct: 42, belowTarget: true },
        { date: '2026-12-09', availabilityPct: null, belowTarget: false },
      ],
    },
  ],
  tickets: { due: 4, withinSla: 3, withinSlaPct: 75, belowTarget: true },
}

beforeEach(() => {
  document.cookie= 'XSRF-TOKEN=t; path=/'
})
afterEach(() => vi.unstubAllGlobals())

describe('labels', () => {
  test('rates read as percentages with a decimal comma', () => {
    expect(percentOf(0.0312)).toBe('3,1 %')
    expect(percentOf(1)).toBe('100,0 %')
  })

  test('minutes read as hours and minutes', () => {
    expect(minutesText(1100)).toBe('18 h 20 min')
    expect(minutesText(45)).toBe('45 min')
    expect(minutesText(120)).toBe('2 h')
  })

  test('periods are written out', () => {
    expect(periodText('DAY', '2026-12-09', '2026-12-09')).toBe('9 de dezembro de 2026')
    expect(periodText('WEEK', '2026-12-07', '2026-12-13')).toBe('Semana de 7 a 13 de dezembro')
    expect(periodText('WEEK', '2026-11-30', '2026-12-06')).toBe('Semana de 30 de novembro a 6 de dezembro')
    expect(periodText('MONTH', '2026-12-01', '2026-12-31')).toBe('dezembro de 2026')
  })
})

describe('indicators', () => {
  test('opens on this week with usage and availability side by side per hub', async () => {
    const server= fakeServer({
      'GET /api/client/kpis': { body: WEEK_USAGE },
      'GET /api/client/sla': { body: WEEK_SLA },
    })
    render(<Indicators today={TODAY} />)

    expect(await screen.findByRole('heading', { name: 'Semana de 7 a 13 de dezembro' })).toBeInTheDocument()
    expect(document.querySelector('.lead')).toHaveTextContent('42 viagens, 18 h 20 min em uso, 3,1 % de utilização da frota.')
    expect(server.calls.map(call => call.path)).toEqual(expect.arrayContaining([
      '/api/client/kpis?period=WEEK&date=2026-12-09',
      '/api/client/sla?period=WEEK&date=2026-12-09',
    ]))

    const late= screen.getByRole('row', { name: /HUB-02/ })
    expect(within(late).getByText('71,0 %')).toBeInTheDocument()
    expect(within(late).getByText('Abaixo da meta')).toBeInTheDocument()
    expect(within(screen.getByRole('row', { name: /HUB-01/ })).queryByText('Abaixo da meta')).not.toBeInTheDocument()
    expect(screen.getByRole('columnheader', { name: /Disponibilidade \(meta 90 %\)/ })).toBeInTheDocument()
  })

  test('says how many tickets were closed on time against the target', async () => {
    fakeServer({ 'GET /api/client/kpis': { body: WEEK_USAGE }, 'GET /api/client/sla': { body: WEEK_SLA } })
    render(<Indicators today={TODAY} />)

    const tickets= await screen.findByRole('region', { name: 'Tickets de manutenção' })
    expect(within(tickets).getByText('3 de 4 tickets fechados dentro do prazo (75,0 %). Meta: 95 %.')).toBeInTheDocument()
    expect(within(tickets).getByText('Abaixo da meta')).toBeInTheDocument()
  })

  test('the day by day availability of a hub is one tap away', async () => {
    fakeServer({ 'GET /api/client/kpis': { body: WEEK_USAGE }, 'GET /api/client/sla': { body: WEEK_SLA } })
    render(<Indicators today={TODAY} />)

    await userEvent.click(await screen.findByText('Disponibilidade por dia, HUB-02'))

    expect(screen.getByText('42,0 %')).toBeInTheDocument()
    expect(screen.getByText('Sem dados')).toBeInTheDocument()
  })

  test('a month shows usage only and explains why availability is missing', async () => {
    const server= fakeServer({
      'GET /api/client/kpis': call => ({
        body: call.path.includes('MONTH') ? { ...WEEK_USAGE, period: 'MONTH', from: '2026-12-01', to: '2026-12-31' } : WEEK_USAGE,
      }),
      'GET /api/client/sla': { body: WEEK_SLA },
    })
    render(<Indicators today={TODAY} />)
    await screen.findByRole('heading', { name: 'Semana de 7 a 13 de dezembro' })

    await userEvent.click(screen.getByLabelText('Mês'))

    expect(await screen.findByRole('heading', { name: 'dezembro de 2026' })).toBeInTheDocument()
    expect(screen.getByText('A disponibilidade e os prazos dos tickets contam-se por dia ou por semana.')).toBeInTheDocument()
    expect(server.calls.filter(call => call.path.startsWith('/api/client/sla?period=MONTH'))).toHaveLength(0)
  })

  test('exports the same period as a file', async () => {
    fakeServer({ 'GET /api/client/kpis': { body: WEEK_USAGE }, 'GET /api/client/sla': { body: WEEK_SLA } })
    render(<Indicators today={TODAY} />)
    await screen.findByRole('heading', { name: 'Semana de 7 a 13 de dezembro' })

    expect(screen.getByRole('link', { name: 'Exportar CSV' }))
      .toHaveAttribute('href', '/api/client/kpis/export?period=WEEK&date=2026-12-09&format=CSV')
    expect(screen.getByRole('link', { name: 'Exportar PDF' }))
      .toHaveAttribute('href', '/api/client/kpis/export?period=WEEK&date=2026-12-09&format=PDF')
  })

  test('a failure can be retried', async () => {
    fakeServer({ 'GET /api/client/kpis': { status: 500 }, 'GET /api/client/sla': { body: WEEK_SLA } })
    render(<Indicators today={TODAY} />)

    expect(await screen.findByRole('alert')).toHaveTextContent('O servidor não respondeu como esperado.')
    expect(screen.getByRole('button', { name: 'Tentar outra vez' })).toBeInTheDocument()
  })
})

const HUBS: ClientHub[]= [
  { code: 'HUB-01', name: 'Praça', location: { lat: 41.5, lon: -7.64 }, capacity: 10, vehicles: 2 },
  { code: 'HUB-02', name: 'Vila Alta', location: { lat: 41.51, lon: -7.63 }, capacity: 6, vehicles: 0 },
]

const VEHICLES: ClientVehicle[]= [
  { id: 'EB-001', type: 'E_BIKE', state: 'AVAILABLE', batteryPercent: 87, hubCode: 'HUB-01', lastReadingAt: null, position: null },
  { id: 'EB-002', type: 'E_BIKE', state: 'MAINTENANCE', batteryPercent: 40, hubCode: 'HUB-01', lastReadingAt: null, position: null },
  {
    id: 'ES-003', type: 'E_SCOOTER', state: 'IN_USE', batteryPercent: 63, hubCode: null, lastReadingAt: null,
    position: { lat: 41.5031, lon: -7.6412 },
  },
]

describe('fleet', () => {
  test('counts the vehicles by state and lists the ones on a trip apart', async () => {
    fakeServer({ 'GET /api/client/hubs': { body: HUBS }, 'GET /api/client/vehicles': { body: VEHICLES } })
    render(<Fleet />)

    expect(await screen.findByText('1 disponível')).toBeInTheDocument()
    expect(screen.getByText('1 em manutenção')).toBeInTheDocument()
    expect(screen.getByText('1 em viagem')).toBeInTheDocument()
    const trips= screen.getByRole('region', { name: 'Fora de um hub' })
    expect(within(trips).getByText('ES-003')).toBeInTheDocument()
  })

  test('a vehicle dot on the map says its code and state', async () => {
    fakeServer({ 'GET /api/client/hubs': { body: HUBS }, 'GET /api/client/vehicles': { body: VEHICLES } })
    const { container } = render(<Fleet />)

    await waitFor(() => expect(container.querySelector('path.leaflet-interactive')).not.toBeNull())
    fireEvent.mouseOver(container.querySelector('path.leaflet-interactive') as Element)

    expect(await screen.findByText('ES-003, em viagem')).toBeInTheDocument()
  })

  test('choosing a hub shows its vehicles with state and battery', async () => {
    fakeServer({ 'GET /api/client/hubs': { body: HUBS }, 'GET /api/client/vehicles': { body: VEHICLES } })
    render(<Fleet />)

    await userEvent.click(await screen.findByRole('button', { name: /HUB-01/ }))

    const hub= screen.getByRole('region', { name: 'Praça (HUB-01)' })
    expect(within(hub).getByText('2 de 10 lugares ocupados')).toBeInTheDocument()
    const bike= within(hub).getByText('EB-002').closest('li') as HTMLElement
    expect(within(bike).getByText('Em manutenção')).toBeInTheDocument()
    expect(within(bike).getByText('40 %')).toBeInTheDocument()
  })

  test('a hub without vehicles says so', async () => {
    fakeServer({ 'GET /api/client/hubs': { body: HUBS }, 'GET /api/client/vehicles': { body: VEHICLES } })
    render(<Fleet />)

    await userEvent.click(await screen.findByRole('button', { name: /HUB-02/ }))

    expect(screen.getByText('Este hub não tem veículos agora.')).toBeInTheDocument()
  })

  test('the fleet refreshes itself every 5 seconds, so trips move on the map', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    let battery= 61
    const server= fakeServer({
      'GET /api/client/hubs': { body: HUBS },
      'GET /api/client/vehicles': () => ({
        body: VEHICLES.map(vehicle => vehicle.id === 'ES-003' ? { ...vehicle, batteryPercent: battery } : vehicle),
      }),
    })
    render(<Fleet />)
    const trips= await screen.findByRole('region', { name: 'Fora de um hub' })
    expect(within(trips).getByText('61 %')).toBeInTheDocument()

    battery= 60
    await vi.advanceTimersByTimeAsync(5_000)

    expect(await within(trips).findByText('60 %')).toBeInTheDocument()
    expect(server.calls.filter(call => call.path === '/api/client/vehicles').length).toBeGreaterThanOrEqual(2)
    vi.useRealTimers()
  })
})

function clientTicket(overrides: Partial<ClientTicket>): ClientTicket {
  return {
    id: 't1', vehicleCode: 'EB-002', hubCode: 'HUB-01', faultCode: 'BRAKE', severity: 'BLOCKING', status: 'OPEN',
    openedAt: '2026-12-08T09:00:00Z', slaDeadline: '2026-12-09T09:00:00Z', closedAt: null, closedWithinSla: null,
    ...overrides,
  }
}

describe('tickets', () => {
  const NOW= new Date('2026-12-09T12:00:00Z')

  test('lists the open tickets with their state and deadline, late ones marked', async () => {
    const server= fakeServer({
      'GET /api/client/tickets': {
        body: [
          clientTicket({}),
          clientTicket({ id: 't2', vehicleCode: 'ES-004', status: 'ASSIGNED', severity: 'MINOR', slaDeadline: '2026-12-11T09:00:00Z' }),
        ],
      },
    })
    render(<Tickets now={NOW} />)

    const late= (await screen.findByText('EB-002')).closest('li') as HTMLElement
    expect(within(late).getByText('Aberto')).toBeInTheDocument()
    expect(within(late).getByText('Prazo ultrapassado')).toBeInTheDocument()
    const assigned= screen.getByText('ES-004').closest('li') as HTMLElement
    expect(within(assigned).getByText('Atribuído')).toBeInTheDocument()
    expect(within(assigned).queryByText('Prazo ultrapassado')).not.toBeInTheDocument()
    expect(server.calls[0].path).toBe('/api/client/tickets?status=OPEN,ASSIGNED')
  })

  test('closed tickets say whether they were closed within the deadline', async () => {
    const server= fakeServer({
      'GET /api/client/tickets': call => ({
        body: call.path.endsWith('CLOSED')
          ? [clientTicket({ status: 'CLOSED', closedAt: '2026-12-09T08:00:00Z', closedWithinSla: true }),
              clientTicket({ id: 't3', vehicleCode: 'EB-009', status: 'CLOSED', closedAt: '2026-12-09T10:00:00Z', closedWithinSla: false })]
          : [],
      }),
    })
    render(<Tickets now={NOW} />)
    await screen.findByText('Não há tickets abertos.')

    await userEvent.click(screen.getByLabelText('Fechados'))

    expect(await screen.findByText('Fechado dentro do prazo')).toBeInTheDocument()
    expect(screen.getByText('Fechado fora do prazo')).toBeInTheDocument()
    expect(server.calls.at(-1)?.path).toBe('/api/client/tickets?status=CLOSED')
  })

  const DETAIL= {
    ...clientTicket({ status: 'CLOSED', closedAt: '2026-12-09T08:00:00Z', closedWithinSla: true }),
    repairNotes: 'Troquei as pastilhas dos travões.',
    damageCause: 'Desgaste normal de uso.',
  }

  function closedServer(detail: Record<string, unknown> | { status: number; body: unknown }= { body: DETAIL }) {
    return fakeServer({
      'GET /api/client/tickets': call => ({
        body: call.path.endsWith('CLOSED') ? [clientTicket({ status: 'CLOSED', closedAt: '2026-12-09T08:00:00Z', closedWithinSla: true })] : [],
      }),
      'GET /api/client/tickets/t1': detail as { status?: number; body?: unknown },
    })
  }

  test('a closed ticket opens a dialog with what the technician wrote', async () => {
    const server= closedServer()
    render(<Tickets now={NOW} />)
    await screen.findByText('Não há tickets abertos.')
    await userEvent.click(screen.getByLabelText('Fechados'))

    await userEvent.click(await screen.findByRole('button', { name: 'Ver detalhes do EB-002' }))

    const dialog= await screen.findByRole('dialog', { name: 'Ticket fechado do EB-002' })
    expect(await within(dialog).findByText('Troquei as pastilhas dos travões.')).toBeInTheDocument()
    expect(within(dialog).getByText('Desgaste normal de uso.')).toBeInTheDocument()
    expect(within(dialog).getByText('O que foi reparado')).toBeInTheDocument()
    expect(within(dialog).getByText('Causa do dano')).toBeInTheDocument()
    expect(within(dialog).getByText('Fechado dentro do prazo')).toBeInTheDocument()
    expect(server.calls.at(-1)?.path).toBe('/api/client/tickets/t1')
  })

  test('Escape closes the dialog and focus goes back to the button', async () => {
    closedServer()
    render(<Tickets now={NOW} />)
    await screen.findByText('Não há tickets abertos.')
    await userEvent.click(screen.getByLabelText('Fechados'))
    const button= await screen.findByRole('button', { name: 'Ver detalhes do EB-002' })
    await userEvent.click(button)
    await screen.findByRole('dialog', { name: 'Ticket fechado do EB-002' })

    await userEvent.keyboard('{Escape}')

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(button).toHaveFocus()
  })

  test('the dialog says so when the details cannot be loaded', async () => {
    closedServer({ status: 404, body: { message: 'Ticket not found' } })
    render(<Tickets now={NOW} />)
    await screen.findByText('Não há tickets abertos.')
    await userEvent.click(screen.getByLabelText('Fechados'))

    await userEvent.click(await screen.findByRole('button', { name: 'Ver detalhes do EB-002' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Este ticket já não existe.')
  })

  test('open tickets have no details button', async () => {
    fakeServer({ 'GET /api/client/tickets': { body: [clientTicket({})] } })
    render(<Tickets now={NOW} />)

    await screen.findByText('EB-002')

    expect(screen.queryByRole('button', { name: /Ver detalhes/ })).not.toBeInTheDocument()
  })
})

const PENDING: ResidentRequestView= {
  id: 'r1', accountId: 'a1', name: 'Marta Silva', email: 'marta@example.com', status: 'PENDING', requestedAt: '2026-12-08T10:00:00Z',
}

describe('residents', () => {
  test('a pending request can be approved and moves to the decided ones', async () => {
    let decided= false
    const server= fakeServer({
      'GET /api/client/resident-requests': () => ({ body: [{ ...PENDING, status: decided ? 'APPROVED' : 'PENDING' }] }),
      'POST /api/client/resident-requests/r1/approve': () => {
        decided= true
        return { body: { ...PENDING, status: 'APPROVED' } }
      },
    })
    const onDecided= vi.fn()
    render(<Residents onDecided={onDecided} />)

    const waiting= await screen.findByRole('region', { name: 'À espera de decisão' })
    await userEvent.click(within(waiting).getByRole('button', { name: 'Aprovar Marta Silva' }))

    const done= await screen.findByRole('region', { name: 'Decididos' })
    expect(within(done).getByText('Aprovado')).toBeInTheDocument()
    expect(screen.getByText('Não há pedidos à espera.')).toBeInTheDocument()
    expect(server.calls.some(call => call.method === 'POST' && call.headers['x-xsrf-token'] === 't')).toBe(true)
    expect(onDecided).toHaveBeenCalled()
  })

  test('a request someone else already decided is explained and the list reloads', async () => {
    const server= fakeServer({
      'GET /api/client/resident-requests': { body: [PENDING] },
      'POST /api/client/resident-requests/r1/reject': { status: 409 },
    })
    render(<Residents onDecided={vi.fn()} />)

    await userEvent.click(await screen.findByRole('button', { name: 'Rejeitar Marta Silva' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Este pedido já foi decidido. A lista foi atualizada.')
    expect(server.calls.filter(call => call.method === 'GET')).toHaveLength(2)
  })
})

describe('users', () => {
  const CARLOS= { id: 'm1', name: 'Carlos Antunes', email: 'carlos@example.com', role: 'CLIENT_MANAGER' }
  const MARTA= { id: 'u1', name: 'Marta Silva', email: 'marta@example.com', role: 'USER' }

  test('lists the managers and the approved residents of the organisation apart', async () => {
    fakeServer({ 'GET /api/client/users': { body: [CARLOS, MARTA] } })
    render(<Users />)

    const managers= await screen.findByRole('region', { name: 'Gestores' })
    expect(within(managers).getByText('Carlos Antunes')).toBeInTheDocument()
    expect(within(managers).queryByText('Marta Silva')).toBeNull()
    const residents= screen.getByRole('region', { name: 'Residentes aprovados' })
    expect(within(residents).getByText('Marta Silva')).toBeInTheDocument()
    expect(within(residents).getByText('marta@example.com')).toBeInTheDocument()
  })

  test('with no residents it says where they come from', async () => {
    fakeServer({ 'GET /api/client/users': { body: [CARLOS] } })
    render(<Users />)

    expect(await screen.findByText('Ainda não há residentes aprovados. Os pedidos chegam em Residentes.')).toBeInTheDocument()
  })

  test('a failed load can be tried again', async () => {
    let failed= false
    const server= fakeServer({
      'GET /api/client/users': () => {
        if (!failed) {
          failed= true
          return { status: 500, body: { message: 'Erro do servidor.' } }
        }
        return { body: [CARLOS] }
      },
    })
    render(<Users />)

    await userEvent.click(await screen.findByRole('button', { name: 'Tentar outra vez' }))

    expect(await screen.findByText('Carlos Antunes')).toBeInTheDocument()
    expect(server.calls).toHaveLength(2)
  })
})

describe('revenue', () => {
  const DECEMBER: ClientRevenue= {
    month: '2026-12', commissionPct: 10, paidCharges: 3, totalCharged: 30, commission: 3, net: 27, unpaidTotal: 8.5,
    unpaid: [
      { id: 'x1', kind: 'TRIP', vehicleCode: 'EB-002', chargedAt: '2026-12-03T10:00:00Z', amount: 4.5, status: 'UNPAID' },
      { id: 'x2', kind: 'NO_SHOW', vehicleCode: 'ES-004', chargedAt: '2026-12-04T10:00:00Z', amount: 4, status: 'PENDING' },
    ],
  }
  const money= (text: string) => new RegExp(text.replace(/ /g, '\\s'))

  test('shows the total charged, the commission and the net amount of this month', async () => {
    const server= fakeServer({ 'GET /api/client/revenue': { body: DECEMBER } })
    render(<Revenue thisMonth="2026-12" />)

    expect(await screen.findByRole('heading', { name: 'Receitas de dezembro de 2026' })).toBeInTheDocument()
    const paid= screen.getByRole('region', { name: 'Pago pelos utilizadores' })
    expect(within(paid).getByRole('row', { name: /Total cobrado/ })).toHaveTextContent(money('30,00 €'))
    expect(within(paid).getByRole('row', { name: /Comissão da PenedoMove/ })).toHaveTextContent(money('3,00 €'))
    expect(within(paid).getByRole('row', { name: /Valor líquido/ })).toHaveTextContent(money('27,00 €'))
    expect(document.querySelector('.lead')).toHaveTextContent('3 pagamentos recebidos. Comissão atual da PenedoMove: 10 %.')
    expect(server.calls[0].path).toBe('/api/client/revenue?month=2026-12')
  })

  test('lists what was not paid apart', async () => {
    fakeServer({ 'GET /api/client/revenue': { body: DECEMBER } })
    render(<Revenue thisMonth="2026-12" />)

    const unpaid= await screen.findByRole('region', { name: 'Por pagar' })
    expect(unpaid).toHaveTextContent(money('2 cobranças, 8,50 €'))
    const [trip, fee]= within(unpaid).getAllByRole('listitem')
    expect(trip).toHaveTextContent('Viagem, EB-002')
    expect(trip).toHaveTextContent('Não paga')
    expect(fee).toHaveTextContent('Taxa de não comparência, ES-004')
    expect(fee).toHaveTextContent('À espera de pagamento')
  })

  test('another month can be chosen, and a month without debts says so', async () => {
    const server= fakeServer({
      'GET /api/client/revenue': call => ({
        body: call.path.endsWith('2026-11') ? { ...DECEMBER, month: '2026-11', unpaid: [], unpaidTotal: 0 } : DECEMBER,
      }),
    })
    render(<Revenue thisMonth="2026-12" />)
    await screen.findByRole('heading', { name: 'Receitas de dezembro de 2026' })

    fireEvent.change(screen.getByLabelText('Mês'), { target: { value: '2026-11' } })

    expect(await screen.findByRole('heading', { name: 'Receitas de novembro de 2026' })).toBeInTheDocument()
    expect(screen.getByText('Nada por pagar neste mês.')).toBeInTheDocument()
    expect(server.calls.at(-1)?.path).toBe('/api/client/revenue?month=2026-11')
  })

  test('a failed load can be tried again', async () => {
    let failed= false
    fakeServer({
      'GET /api/client/revenue': () => {
        if (!failed) {
          failed= true
          return { status: 500 }
        }
        return { body: DECEMBER }
      },
    })
    render(<Revenue thisMonth="2026-12" />)

    await userEvent.click(await screen.findByRole('button', { name: 'Tentar outra vez' }))

    expect(await screen.findByRole('heading', { name: 'Receitas de dezembro de 2026' })).toBeInTheDocument()
  })
})
