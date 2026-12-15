import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import type { ClosedTicket, FaultAlert, TicketView, VehicleToRepair } from '../api/types'
import { fakeServer } from '../test/http'
import { Inbox } from './Inbox'
import { markerLabel, timeLeftText } from './labels'
import { ManualTicketForm } from './ManualTicketForm'
import { VehicleDetail } from './VehicleDetail'

const ME= 'sofia-id'

function ticket(overrides: Partial<TicketView>= {}): TicketView {
  return {
    id: 't1', vehicleCode: 'EB-001', hubCode: 'HUB-01', clientName: 'Penedo', faultCode: 'BRAKE',
    severity: 'BLOCKING', status: 'OPEN', openedAt: '2026-12-09T08:00:00Z', slaDeadline: '2026-12-10T08:00:00Z',
    timeLeft: 300, urgency: 'ON_TRACK', assignee: null, ...overrides,
  }
}

function vehicle(overrides: Partial<VehicleToRepair>= {}): VehicleToRepair {
  return {
    code: 'EB-001', type: 'E_BIKE', hubCode: 'HUB-01', lat: 40.64, lon: -8.65,
    lastReadingAt: '2026-12-09T10:15:00Z', faultCode: 'BRAKE', ticket: ticket(), ...overrides,
  }
}

const ALERT: FaultAlert= {
  id: 'a1', vehicleId: 'ES-002', hubId: 'HUB-01', faultCode: 'MOTOR', readingAt: '2026-12-09T10:00:00Z',
  status: 'OPEN', ticketId: null,
}

beforeEach(() => {
  document.cookie= 'XSRF-TOKEN=t; path=/'
})
afterEach(() => vi.unstubAllGlobals())

describe('inbox', () => {
  test('faults without a ticket come first, then the tickets with the least time left first', () => {
    const vehicles= [
      vehicle({ code: 'EB-001', ticket: ticket({ vehicleCode: 'EB-001', timeLeft: 600 }) }),
      vehicle({ code: 'ES-002', type: 'E_SCOOTER', faultCode: 'MOTOR', ticket: null }),
      vehicle({ code: 'EB-003', ticket: ticket({ id: 't3', vehicleCode: 'EB-003', timeLeft: -65, urgency: 'OVERDUE' }) }),
    ]
    render(<Inbox vehicles={vehicles} selected={null} me={ME} onSelect={vi.fn()} />)

    const faults= screen.getByRole('region', { name: 'Avarias sem ticket' })
    expect(within(faults).getAllByRole('listitem')).toHaveLength(1)
    expect(within(faults).getByText(/ES-002/)).toBeInTheDocument()
    expect(within(faults).getByText(/Motor/)).toBeInTheDocument()

    const tickets= within(screen.getByRole('region', { name: 'Tickets por prazo' })).getAllByRole('listitem')
    expect(tickets.map(item => within(item).getByText(/^E[BS]-\d+/).textContent)).toEqual(['EB-003', 'EB-001'])
  })

  test('urgency is written out, not shown by colour alone', () => {
    const vehicles= [
      vehicle({ code: 'EB-003', ticket: ticket({ vehicleCode: 'EB-003', timeLeft: -65, urgency: 'OVERDUE' }) }),
      vehicle({ code: 'EB-004', ticket: ticket({ id: 't4', vehicleCode: 'EB-004', timeLeft: 180, urgency: 'DUE_SOON' }) }),
    ]
    render(<Inbox vehicles={vehicles} selected={null} me={ME} onSelect={vi.fn()} />)

    expect(screen.getByText('Atrasado há 1 h 5 min')).toBeInTheDocument()
    expect(screen.getByText('Faltam 3 h')).toBeInTheDocument()
  })

  test('says who is working on each ticket', () => {
    const vehicles= [
      vehicle({ code: 'EB-001', ticket: ticket({ status: 'ASSIGNED', assignee: { id: ME, name: 'Sofia' } }) }),
      vehicle({ code: 'EB-002', ticket: ticket({ id: 't2', vehicleCode: 'EB-002', status: 'ASSIGNED', assignee: { id: 'x', name: 'Ana' } }) }),
      vehicle({ code: 'EB-005', ticket: ticket({ id: 't5', vehicleCode: 'EB-005' }) }),
    ]
    render(<Inbox vehicles={vehicles} selected={null} me={ME} onSelect={vi.fn()} />)

    expect(screen.getByText('Consigo')).toBeInTheDocument()
    expect(screen.getByText('Com Ana')).toBeInTheDocument()
    expect(screen.getByText('Ninguém pegou ainda')).toBeInTheDocument()
  })

  test('choosing a row selects its vehicle', async () => {
    const onSelect= vi.fn()
    render(<Inbox vehicles={[vehicle()]} selected={null} me={ME} onSelect={onSelect} />)

    await userEvent.click(screen.getByRole('button', { name: /EB-001/ }))

    expect(onSelect).toHaveBeenCalledWith('EB-001')
  })

  test('with no vehicles in maintenance it says so', () => {
    render(<Inbox vehicles={[]} selected={null} me={ME} onSelect={vi.fn()} />)

    expect(screen.getByText('Não há veículos avariados. Quando um veículo reportar uma avaria, aparece aqui.')).toBeInTheDocument()
  })
})

describe('vehicle detail', () => {
  test('a fault from an alert opens its ticket through the alert, with the chosen severity', async () => {
    const server= fakeServer({ 'POST /api/technician/alerts/a1/ticket': { body: { ...ALERT, status: 'TICKETED', ticketId: 't9' } } })
    const onChanged= vi.fn()
    render(<VehicleDetail vehicle={vehicle({ code: 'ES-002', type: 'E_SCOOTER', faultCode: 'MOTOR', ticket: null })}
                          alert={ALERT} me={ME} onChanged={onChanged} onClose={vi.fn()} />)

    await userEvent.click(screen.getByLabelText(/Avaria menor/))
    await userEvent.click(screen.getByRole('button', { name: 'Abrir ticket' }))

    await vi.waitFor(() => expect(onChanged).toHaveBeenCalled())
    expect(server.calls[0].body).toEqual({ severity: 'MINOR' })
    expect(server.calls[0].headers['x-xsrf-token']).toBe('t')
  })

  test('a vehicle in maintenance without an alert or a known fault asks for the fault', async () => {
    const server= fakeServer({ 'POST /api/technician/tickets': { status: 201, body: {} } })
    const onChanged= vi.fn()
    render(<VehicleDetail vehicle={vehicle({ faultCode: null, ticket: null })} alert={null} me={ME}
                          onChanged={onChanged} onClose={vi.fn()} />)

    await userEvent.selectOptions(screen.getByLabelText('Tipo de avaria'), 'BATTERY')
    await userEvent.click(screen.getByLabelText(/Não pode ser usado/))
    await userEvent.click(screen.getByRole('button', { name: 'Abrir ticket' }))

    await vi.waitFor(() => expect(onChanged).toHaveBeenCalled())
    expect(server.calls[0].body).toEqual({ vehicleCode: 'EB-001', faultCode: 'BATTERY', severity: 'BLOCKING' })
  })

  test('an open ticket that nobody has can be taken', async () => {
    const server= fakeServer({ 'POST /api/technician/tickets/t1/assign-to-me': { body: ticket({ status: 'ASSIGNED' }) } })
    const onChanged= vi.fn()
    render(<VehicleDetail vehicle={vehicle()} alert={null} me={ME} onChanged={onChanged} onClose={vi.fn()} />)

    expect(screen.getByText(/Bloqueante/)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Ficar com este ticket' }))

    await vi.waitFor(() => expect(onChanged).toHaveBeenCalled())
    expect(server.calls[0].method).toBe('POST')
  })

  test('closing my ticket sends the repair and the cause and shows the outcome', async () => {
    const closed: ClosedTicket= {
      id: 't1', vehicleCode: 'EB-001', status: 'CLOSED', closedAt: '2026-12-09T12:00:00Z',
      slaDeadline: '2026-12-10T08:00:00Z', closedWithinSla: true, repairNotes: 'Pastilhas novas',
      damageCause: 'Desgaste', vehicleState: 'AVAILABLE',
    }
    const server= fakeServer({ 'POST /api/technician/tickets/t1/close': { body: closed } })
    const onChanged= vi.fn()
    render(<VehicleDetail vehicle={vehicle({ ticket: ticket({ status: 'ASSIGNED', assignee: { id: ME, name: 'Sofia' } }) })}
                          alert={null} me={ME} onChanged={onChanged} onClose={vi.fn()} />)

    await userEvent.click(screen.getByRole('button', { name: 'Fechar ticket' }))
    await userEvent.type(screen.getByLabelText('O que foi reparado'), 'Pastilhas novas')
    await userEvent.type(screen.getByLabelText('Causa da avaria'), 'Desgaste')
    await userEvent.click(screen.getByRole('button', { name: 'Registar e fechar' }))

    expect(await screen.findByText('Fechado dentro do prazo.')).toBeInTheDocument()
    expect(screen.getByText('O veículo voltou a estar disponível.')).toBeInTheDocument()
    expect(server.calls[0].body).toEqual({ repairNotes: 'Pastilhas novas', damageCause: 'Desgaste' })
    expect(onChanged).toHaveBeenCalled()
  })

  test('a vehicle left below the minimum battery is reported as unavailable', async () => {
    const closed: ClosedTicket= {
      id: 't1', vehicleCode: 'EB-001', status: 'CLOSED', closedAt: '2026-12-10T09:00:00Z',
      slaDeadline: '2026-12-10T08:00:00Z', closedWithinSla: false, repairNotes: 'a', damageCause: 'b',
      vehicleState: 'UNAVAILABLE',
    }
    fakeServer({ 'POST /api/technician/tickets/t1/close': { body: closed } })
    render(<VehicleDetail vehicle={vehicle({ ticket: ticket({ status: 'ASSIGNED', assignee: { id: ME, name: 'Sofia' } }) })}
                          alert={null} me={ME} onChanged={vi.fn()} onClose={vi.fn()} />)

    await userEvent.click(screen.getByRole('button', { name: 'Fechar ticket' }))
    await userEvent.type(screen.getByLabelText('O que foi reparado'), 'a')
    await userEvent.type(screen.getByLabelText('Causa da avaria'), 'b')
    await userEvent.click(screen.getByRole('button', { name: 'Registar e fechar' }))

    expect(await screen.findByText('Fechado depois do prazo.')).toBeInTheDocument()
    expect(screen.getByText('O veículo fica indisponível até a bateria carregar.')).toBeInTheDocument()
  })

  test('closing while the vehicle is still in a trip is refused in Portuguese', async () => {
    fakeServer({
      'POST /api/technician/tickets/t1/close': {
        status: 409,
        body: { message: 'The vehicle is still in a trip. Close the ticket after the trip ends.' },
      },
    })
    render(<VehicleDetail vehicle={vehicle({ ticket: ticket({ status: 'ASSIGNED', assignee: { id: ME, name: 'Sofia' } }) })}
                          alert={null} me={ME} onChanged={vi.fn()} onClose={vi.fn()} />)

    await userEvent.click(screen.getByRole('button', { name: 'Fechar ticket' }))
    await userEvent.type(screen.getByLabelText('O que foi reparado'), 'a')
    await userEvent.type(screen.getByLabelText('Causa da avaria'), 'b')
    await userEvent.click(screen.getByRole('button', { name: 'Registar e fechar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('O veículo ainda está numa viagem. Feche o ticket quando a viagem acabar.')
  })

  test("another technician's ticket shows who has it and offers no action", () => {
    render(<VehicleDetail vehicle={vehicle({ ticket: ticket({ status: 'ASSIGNED', assignee: { id: 'x', name: 'Ana' } }) })}
                          alert={null} me={ME} onChanged={vi.fn()} onClose={vi.fn()} />)

    expect(screen.getByText('Está com Ana.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Ficar com este ticket' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Fechar ticket' })).not.toBeInTheDocument()
  })

  test('a refusal from the server is shown in Portuguese', async () => {
    fakeServer({ 'POST /api/technician/tickets/t1/assign-to-me': { status: 409, body: { message: 'The ticket is already assigned.' } } })
    render(<VehicleDetail vehicle={vehicle()} alert={null} me={ME} onChanged={vi.fn()} onClose={vi.fn()} />)

    await userEvent.click(screen.getByRole('button', { name: 'Ficar com este ticket' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Outro técnico já ficou com este ticket.')
  })

  test('shows where the vehicle was last read', () => {
    render(<VehicleDetail vehicle={vehicle()} alert={null} me={ME} onChanged={vi.fn()} onClose={vi.fn()} />)

    expect(screen.getByRole('heading', { name: 'EB-001' })).toBeInTheDocument()
    expect(screen.getByText(/Bicicleta elétrica, hub HUB-01/)).toBeInTheDocument()
    expect(screen.getByText(/Travões/)).toBeInTheDocument()
  })

  test('a vehicle that never reported its position says it is shown at its hub', () => {
    render(<VehicleDetail vehicle={vehicle({ lastReadingAt: null })} alert={null} me={ME} onChanged={vi.fn()} onClose={vi.fn()} />)

    expect(screen.getByText('Sem leituras. No mapa aparece no hub.')).toBeInTheDocument()
  })
})

describe('ticket by hand', () => {
  test('opens a ticket for any vehicle by its code', async () => {
    const server= fakeServer({ 'POST /api/technician/tickets': { status: 201, body: {} } })
    const onOpened= vi.fn()
    render(<ManualTicketForm onOpened={onOpened} onCancel={vi.fn()} />)

    await userEvent.type(screen.getByLabelText('Código do veículo'), ' eb-007 ')
    await userEvent.selectOptions(screen.getByLabelText('Tipo de avaria'), 'BRAKE')
    await userEvent.click(screen.getByLabelText(/Não pode ser usado/))
    await userEvent.click(screen.getByRole('button', { name: 'Abrir ticket' }))

    await vi.waitFor(() => expect(onOpened).toHaveBeenCalledWith('EB-007'))
    expect(server.calls[0].body).toEqual({ vehicleCode: 'EB-007', faultCode: 'BRAKE', severity: 'BLOCKING' })
  })

  test('an unknown vehicle is reported', async () => {
    fakeServer({ 'POST /api/technician/tickets': { status: 404, body: { message: 'Vehicle not found' } } })
    render(<ManualTicketForm onOpened={vi.fn()} onCancel={vi.fn()} />)

    await userEvent.type(screen.getByLabelText('Código do veículo'), 'XX-1')
    await userEvent.selectOptions(screen.getByLabelText('Tipo de avaria'), 'GPS')
    await userEvent.click(screen.getByLabelText(/Avaria menor/))
    await userEvent.click(screen.getByRole('button', { name: 'Abrir ticket' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Não há nenhum veículo com esse código.')
  })
})

describe('labels', () => {
  test('time left reads as hours and minutes, overdue as time late', () => {
    expect(timeLeftText(300)).toBe('Faltam 5 h')
    expect(timeLeftText(75)).toBe('Faltam 1 h 15 min')
    expect(timeLeftText(40)).toBe('Faltam 40 min')
    expect(timeLeftText(-1)).toBe('Atrasado há 1 min')
    expect(timeLeftText(-125)).toBe('Atrasado há 2 h 5 min')
  })

  test('the map marker says new, late or the hours left', () => {
    expect(markerLabel(vehicle({ ticket: null }))).toBe('novo')
    expect(markerLabel(vehicle({ ticket: ticket({ timeLeft: -5, urgency: 'OVERDUE' }) }))).toBe('atraso')
    expect(markerLabel(vehicle({ ticket: ticket({ timeLeft: 300 }) }))).toBe('5 h')
    expect(markerLabel(vehicle({ ticket: ticket({ timeLeft: 20, urgency: 'DUE_SOON' }) }))).toBe('<1 h')
  })
})
