import { fireEvent, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import type { Booking, HubOnMap, Trip } from '../api/types'
import { fakeServer } from '../test/http'
import { BookingCard, Receipt, TripCard } from './StatusCards'
import { HubSheet } from './HubSheet'
import { hubLabel } from './format'

const HUB: HubOnMap= { code: 'HUB-01', clientId: 'c1', name: 'Largo da Feira', lat: 40.64, lon: -8.65, available: { E_BIKE: 1, E_SCOOTER: 1 } }
const OTHER: HubOnMap= { code: 'HUB-02', clientId: 'c1', name: 'Estação', lat: 40.64, lon: -8.64, available: { E_BIKE: 0, E_SCOOTER: 0 } }
const SEARCH= [{
  hubCode: 'HUB-01',
  hubName: 'Largo da Feira',
  distanceMetres: null,
  vehicles: [
    { code: 'ES-002', type: 'E_SCOOTER', batteryPercent: 34 },
    { code: 'EB-001', type: 'E_BIKE', batteryPercent: 87 },
  ],
}]

function minutesFromNow(minutes: number): string {
  return new Date(Date.now() + minutes * 60_000).toISOString()
}

beforeEach(() => {
  document.cookie= 'XSRF-TOKEN=t; path=/'
})
afterEach(() => vi.unstubAllGlobals())

describe('hub sheet', () => {
  test('lists the available vehicles of the hub with their battery, fullest first', async () => {
    fakeServer({ 'GET /api/user/vehicles/search': { body: SEARCH } })
    render(<HubSheet hub={HUB} busy={false} onBooked={vi.fn()} onStarted={vi.fn()} onClose={vi.fn()} onChoose={vi.fn()} onRoutes={vi.fn()} />)

    const items= await screen.findAllByRole('listitem')
    expect(items).toHaveLength(2)
    expect(within(items[0]).getByText('Bicicleta elétrica')).toBeInTheDocument()
    expect(within(items[0]).getByText('EB-001')).toBeInTheDocument()
    expect(within(items[0]).getByText('87 %')).toBeInTheDocument()
    expect(within(items[1]).getByText('34 %')).toBeInTheDocument()
  })

  test('an empty hub suggests the nearest hubs with vehicles and opens the chosen one', async () => {
    const user= userEvent.setup()
    const server= fakeServer({
      'GET /api/user/vehicles/search': { body: [{ hubCode: 'HUB-02', hubName: 'Estação', distanceMetres: null, vehicles: [] }] },
      'GET /api/user/vehicles/suggestions': { body: [{ ...SEARCH[0], distanceMetres: 648 }] },
    })
    const onChoose= vi.fn()
    render(<HubSheet hub={OTHER} busy={false} onBooked={vi.fn()} onStarted={vi.fn()} onClose={vi.fn()} onChoose={onChoose} onRoutes={vi.fn()} />)

    expect(await screen.findByText('Não há veículos disponíveis neste hub agora.')).toBeInTheDocument()
    const nearby= await screen.findByRole('button', { name: /Largo da Feira/ })
    expect(nearby).toHaveTextContent('650 m')
    expect(nearby).toHaveTextContent('2 veículos')
    expect(server.calls.at(-1)?.path).toBe('/api/user/vehicles/suggestions?hubCode=HUB-02')

    await user.click(nearby)
    expect(onChoose).toHaveBeenCalledWith('HUB-01')
  })

  test('an empty hub says so when no other hub has vehicles either', async () => {
    fakeServer({
      'GET /api/user/vehicles/search': { body: [] },
      'GET /api/user/vehicles/suggestions': { body: [] },
    })
    render(<HubSheet hub={OTHER} busy={false} onBooked={vi.fn()} onStarted={vi.fn()} onClose={vi.fn()} onChoose={vi.fn()} onRoutes={vi.fn()} />)

    expect(await screen.findByText('Também não há veículos noutros hubs agora.')).toBeInTheDocument()
  })

  test('a failed suggestion search says so, not that no hub has vehicles, and can be tried again', async () => {
    let attempts= 0
    fakeServer({
      'GET /api/user/vehicles/search': { body: [{ hubCode: 'HUB-02', hubName: 'Estação', distanceMetres: null, vehicles: [] }] },
      'GET /api/user/vehicles/suggestions': () => (++attempts === 1 ? { status: 500 } : { body: [{ ...SEARCH[0], distanceMetres: 648 }] }),
    })
    render(<HubSheet hub={OTHER} busy={false} onBooked={vi.fn()} onStarted={vi.fn()} onClose={vi.fn()} onChoose={vi.fn()} onRoutes={vi.fn()} />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível procurar outros hubs.')
    expect(screen.queryByText('Também não há veículos noutros hubs agora.')).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }))

    expect(await screen.findByRole('button', { name: /Largo da Feira/ })).toBeInTheDocument()
    expect(attempts).toBe(2)
  })

  test('the type filter narrows the search to bikes or scooters and back to all', async () => {
    const server= fakeServer({ 'GET /api/user/vehicles/search': { body: SEARCH } })
    render(<HubSheet hub={HUB} busy={false} onBooked={vi.fn()} onStarted={vi.fn()} onClose={vi.fn()} onChoose={vi.fn()} onRoutes={vi.fn()} />)

    await screen.findAllByRole('listitem')
    await userEvent.click(screen.getByLabelText('Bicicletas'))
    await vi.waitFor(() => expect(server.calls.at(-1)?.path).toBe('/api/user/vehicles/search?hubCode=HUB-01&type=E_BIKE'))
    await userEvent.click(screen.getByLabelText('Trotinetes'))
    await vi.waitFor(() => expect(server.calls.at(-1)?.path).toBe('/api/user/vehicles/search?hubCode=HUB-01&type=E_SCOOTER'))
    await userEvent.click(screen.getByLabelText('Todos'))
    await vi.waitFor(() => expect(server.calls.at(-1)?.path).toBe('/api/user/vehicles/search?hubCode=HUB-01'))
  })

  test('the type filter also applies to the suggestions of other hubs', async () => {
    const server= fakeServer({
      'GET /api/user/vehicles/search': { body: [{ hubCode: 'HUB-02', hubName: 'Estação', distanceMetres: null, vehicles: [] }] },
      'GET /api/user/vehicles/suggestions': { body: [{ ...SEARCH[0], distanceMetres: 648 }] },
    })
    render(<HubSheet hub={OTHER} busy={false} onBooked={vi.fn()} onStarted={vi.fn()} onClose={vi.fn()} onChoose={vi.fn()} onRoutes={vi.fn()} />)

    await screen.findByRole('button', { name: /Largo da Feira/ })
    await userEvent.click(screen.getByLabelText('Trotinetes'))

    await vi.waitFor(() => expect(server.calls.at(-1)?.path).toBe('/api/user/vehicles/suggestions?hubCode=HUB-02&type=E_SCOOTER'))
  })

  test('with the rider position the search asks for the distance from the rider', async () => {
    const server= fakeServer({ 'GET /api/user/vehicles/search': { body: SEARCH } })
    render(<HubSheet hub={HUB} me={{ lat: 40.6, lon: -8.6 }} busy={false} onBooked={vi.fn()} onStarted={vi.fn()} onClose={vi.fn()} onChoose={vi.fn()} onRoutes={vi.fn()} />)

    await screen.findAllByRole('listitem')
    expect(server.calls[0].path).toBe('/api/user/vehicles/search?hubCode=HUB-01&lat=40.6&lon=-8.6')
  })

  test('with the rider position the suggestions ask for the distance from the rider', async () => {
    const server= fakeServer({
      'GET /api/user/vehicles/search': { body: [{ hubCode: 'HUB-02', hubName: 'Estação', distanceMetres: null, vehicles: [] }] },
      'GET /api/user/vehicles/suggestions': { body: [] },
    })
    render(<HubSheet hub={OTHER} me={{ lat: 40.6, lon: -8.6 }} busy={false} onBooked={vi.fn()} onStarted={vi.fn()} onClose={vi.fn()} onChoose={vi.fn()} onRoutes={vi.fn()} />)

    expect(await screen.findByText('Também não há veículos noutros hubs agora.')).toBeInTheDocument()
    expect(server.calls.at(-1)?.path).toBe('/api/user/vehicles/suggestions?hubCode=HUB-02&lat=40.6&lon=-8.6')
  })

  test('a hub with vehicles asks for no suggestions', async () => {
    const server= fakeServer({ 'GET /api/user/vehicles/search': { body: SEARCH } })
    render(<HubSheet hub={HUB} busy={false} onBooked={vi.fn()} onStarted={vi.fn()} onClose={vi.fn()} onChoose={vi.fn()} onRoutes={vi.fn()} />)

    await screen.findAllByRole('listitem')
    expect(server.calls.some(call => call.path.includes('suggestions'))).toBe(false)
  })

  test('asks the search for this hub only', async () => {
    const server= fakeServer({ 'GET /api/user/vehicles/search': { body: SEARCH } })
    render(<HubSheet hub={HUB} busy={false} onBooked={vi.fn()} onStarted={vi.fn()} onClose={vi.fn()} onChoose={vi.fn()} onRoutes={vi.fn()} />)

    await screen.findAllByRole('listitem')
    expect(server.calls[0].path).toBe('/api/user/vehicles/search?hubCode=HUB-01')
  })

  test('booking a vehicle now sends its code and hands the booking over', async () => {
    const booking= { id: 'b1', vehicleCode: 'EB-001', hubCode: 'HUB-01', status: 'ACTIVE', startAt: minutesFromNow(0), holdUntil: minutesFromNow(20) }
    const server= fakeServer({
      'GET /api/user/vehicles/search': { body: SEARCH },
      'POST /api/user/bookings': { status: 201, body: booking },
    })
    const onBooked= vi.fn()
    render(<HubSheet hub={HUB} busy={false} onBooked={onBooked} onStarted={vi.fn()} onClose={vi.fn()} onChoose={vi.fn()} onRoutes={vi.fn()} />)

    const bike= (await screen.findAllByRole('listitem'))[0]
    await userEvent.click(within(bike).getByRole('button', { name: 'Reservar' }))
    await userEvent.click(within(bike).getByRole('button', { name: 'Confirmar reserva' }))

    const post= server.calls.find(call => call.method === 'POST')
    expect(post?.body).toEqual({ vehicleCode: 'EB-001' })
    expect(onBooked).toHaveBeenCalledWith(booking)
  })

  test('booking without a payment method opens the payment form and books once it is saved', async () => {
    const booking= { id: 'b1', vehicleCode: 'EB-001', hubCode: 'HUB-01', status: 'ACTIVE', startAt: minutesFromNow(0), holdUntil: minutesFromNow(20) }
    let saved= false
    const server= fakeServer({
      'GET /api/user/vehicles/search': { body: SEARCH },
      'GET /api/user/payment-method': () => saved ? { body: { type: 'MB_WAY' } } : { status: 404 },
      'PUT /api/user/payment-method': () => {
        saved= true
        return { body: { type: 'MB_WAY', label: 'MB WAY ••• 789', createdAt: minutesFromNow(0) } }
      },
      'POST /api/user/bookings': () => saved
        ? { status: 201, body: booking }
        : { status: 409, body: { message: 'Add a payment method before booking a vehicle.' } },
    })
    const onBooked= vi.fn()
    render(<HubSheet hub={HUB} busy={false} onBooked={onBooked} onStarted={vi.fn()} onClose={vi.fn()} onChoose={vi.fn()} onRoutes={vi.fn()} />)

    const bike= (await screen.findAllByRole('listitem'))[0]
    await userEvent.click(within(bike).getByRole('button', { name: 'Reservar' }))
    await userEvent.click(within(bike).getByRole('button', { name: 'Confirmar reserva' }))

    const dialog= await screen.findByRole('dialog', { name: 'Adicionar método de pagamento' })
    expect(within(dialog).getByText('Adicione um método de pagamento para reservar a bicicleta elétrica EB-001.')).toBeInTheDocument()
    expect(onBooked).not.toHaveBeenCalled()
    await userEvent.click(await within(dialog).findByLabelText('MB WAY'))
    await userEvent.type(within(dialog).getByLabelText('Número de telemóvel'), '912 345 789')
    await userEvent.click(within(dialog).getByRole('button', { name: 'Guardar e reservar' }))

    await vi.waitFor(() => expect(onBooked).toHaveBeenCalledWith(booking))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(server.calls.filter(call => call.method === 'POST')).toHaveLength(2)
  })

  test('the payment dialog closes with Escape and leaves the warning with a way back', async () => {
    fakeServer({
      'GET /api/user/vehicles/search': { body: SEARCH },
      'GET /api/user/payment-method': { status: 404 },
      'POST /api/user/trips': { status: 409, body: { message: 'Add a payment method before booking a vehicle.' } },
    })
    render(<HubSheet hub={HUB} busy={false} onBooked={vi.fn()} onStarted={vi.fn()} onClose={vi.fn()} onChoose={vi.fn()} onRoutes={vi.fn()} />)

    const scooter= (await screen.findAllByRole('listitem'))[1]
    await userEvent.click(within(scooter).getByRole('button', { name: 'Usar agora' }))
    const dialog= await screen.findByRole('dialog', { name: 'Adicionar método de pagamento' })
    expect(within(dialog).getByRole('button', { name: 'Guardar e começar a viagem' })).toBeInTheDocument()

    await userEvent.keyboard('{Escape}')

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(within(scooter).getByRole('alert')).toHaveTextContent('Adicione um método de pagamento antes de reservar.')
    await userEvent.click(within(scooter).getByRole('button', { name: 'Adicionar método de pagamento' }))
    expect(await screen.findByRole('dialog', { name: 'Adicionar método de pagamento' })).toBeInTheDocument()
  })

  test('booking for later sends the chosen start time', async () => {
    const server= fakeServer({
      'GET /api/user/vehicles/search': { body: SEARCH },
      'POST /api/user/bookings': { status: 201, body: {} },
    })
    render(<HubSheet hub={HUB} busy={false} onBooked={vi.fn()} onStarted={vi.fn()} onClose={vi.fn()} onChoose={vi.fn()} onRoutes={vi.fn()} />)

    const bike= (await screen.findAllByRole('listitem'))[0]
    await userEvent.click(within(bike).getByRole('button', { name: 'Reservar' }))
    await userEvent.click(within(bike).getByLabelText('Mais tarde'))
    const later= new Date(Date.now() + 3 * 3_600_000)
    const pad= (n: number) => String(n).padStart(2, '0')
    const typed= `${later.getFullYear()}-${pad(later.getMonth() + 1)}-${pad(later.getDate())}T${pad(later.getHours())}:${pad(later.getMinutes())}`
    fireEvent.change(within(bike).getByLabelText('Hora de início'), { target: { value: typed } })
    await userEvent.click(within(bike).getByRole('button', { name: 'Confirmar reserva' }))

    const post= server.calls.find(call => call.method === 'POST')
    expect(post?.body).toEqual({ vehicleCode: 'EB-001', startAt: new Date(typed).toISOString() })
  })

  test('using a vehicle now starts a trip at this hub', async () => {
    const trip= { id: 't1', vehicleCode: 'ES-002', status: 'ACTIVE', startHubCode: 'HUB-01', startedAt: minutesFromNow(0) }
    const server= fakeServer({
      'GET /api/user/vehicles/search': { body: SEARCH },
      'POST /api/user/trips': { status: 201, body: trip },
    })
    const onStarted= vi.fn()
    render(<HubSheet hub={HUB} busy={false} onBooked={vi.fn()} onStarted={onStarted} onClose={vi.fn()} onChoose={vi.fn()} onRoutes={vi.fn()} />)

    const scooter= (await screen.findAllByRole('listitem'))[1]
    await userEvent.click(within(scooter).getByRole('button', { name: 'Usar agora' }))

    expect(server.calls.find(call => call.method === 'POST')?.body).toEqual({ hubCode: 'HUB-01', vehicleCode: 'ES-002' })
    expect(onStarted).toHaveBeenCalledWith(trip)
  })

  test('a start time beyond 24 hours is not sent', async () => {
    const server= fakeServer({ 'GET /api/user/vehicles/search': { body: SEARCH } })
    render(<HubSheet hub={HUB} busy={false} onBooked={vi.fn()} onStarted={vi.fn()} onClose={vi.fn()} onChoose={vi.fn()} onRoutes={vi.fn()} />)

    const bike= (await screen.findAllByRole('listitem'))[0]
    await userEvent.click(within(bike).getByRole('button', { name: 'Reservar' }))
    await userEvent.click(within(bike).getByLabelText('Mais tarde'))
    fireEvent.change(within(bike).getByLabelText('Hora de início'), { target: { value: '2099-01-01T10:30' } })
    await userEvent.click(within(bike).getByRole('button', { name: 'Confirmar reserva' }))

    expect(server.calls.some(call => call.method === 'POST')).toBe(false)
  })

  test('a refused booking shows why, in Portuguese', async () => {
    fakeServer({
      'GET /api/user/vehicles/search': { body: SEARCH },
      'POST /api/user/bookings': { status: 409, body: { message: 'Add a payment method before booking a vehicle.' } },
    })
    render(<HubSheet hub={HUB} busy={false} onBooked={vi.fn()} onStarted={vi.fn()} onClose={vi.fn()} onChoose={vi.fn()} onRoutes={vi.fn()} />)

    const bike= (await screen.findAllByRole('listitem'))[0]
    await userEvent.click(within(bike).getByRole('button', { name: 'Reservar' }))
    await userEvent.click(within(bike).getByRole('button', { name: 'Confirmar reserva' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Adicione um método de pagamento antes de reservar.')
  })

  test('each vehicle offers its routes and hands the vehicle over', async () => {
    fakeServer({ 'GET /api/user/vehicles/search': { body: SEARCH } })
    const onRoutes= vi.fn()
    render(<HubSheet hub={HUB} busy={false} onBooked={vi.fn()} onStarted={vi.fn()} onClose={vi.fn()} onChoose={vi.fn()}
                     onRoutes={onRoutes} />)

    const scooter= (await screen.findAllByRole('listitem'))[1]
    await userEvent.click(within(scooter).getByRole('button', { name: 'Ver percursos' }))

    expect(onRoutes).toHaveBeenCalledWith({ code: 'ES-002', type: 'E_SCOOTER', batteryPercent: 34 })
  })

  test('with a booking or trip open the vehicles cannot be taken', async () => {
    fakeServer({ 'GET /api/user/vehicles/search': { body: SEARCH } })
    render(<HubSheet hub={HUB} busy onBooked={vi.fn()} onStarted={vi.fn()} onClose={vi.fn()} onChoose={vi.fn()} onRoutes={vi.fn()} />)

    await screen.findAllByRole('listitem')
    expect(screen.queryByRole('button', { name: 'Reservar' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Ver percursos' })).not.toBeInTheDocument()
    expect(screen.getByText('Já tem uma reserva ou uma viagem em curso.')).toBeInTheDocument()
  })

  test('a hub without vehicles says so', async () => {
    fakeServer({ 'GET /api/user/vehicles/search': { body: [{ ...SEARCH[0], vehicles: [] }] } })
    render(<HubSheet hub={OTHER} busy={false} onBooked={vi.fn()} onStarted={vi.fn()} onClose={vi.fn()} onChoose={vi.fn()} onRoutes={vi.fn()} />)

    expect(await screen.findByText('Não há veículos disponíveis neste hub agora.')).toBeInTheDocument()
  })

  test('a failed search can be tried again', async () => {
    let attempts= 0
    fakeServer({ 'GET /api/user/vehicles/search': () => (++attempts === 1 ? { status: 500 } : { body: SEARCH }) })
    render(<HubSheet hub={HUB} busy={false} onBooked={vi.fn()} onStarted={vi.fn()} onClose={vi.fn()} onChoose={vi.fn()} onRoutes={vi.fn()} />)

    await userEvent.click(await screen.findByRole('button', { name: 'Tentar outra vez' }))

    expect(await screen.findAllByRole('listitem')).toHaveLength(2)
  })
})

describe('hub label', () => {
  test('the marker names the vehicles by type, with Portuguese singular and plural', () => {
    expect(hubLabel({ ...HUB, available: { E_BIKE: 2, E_SCOOTER: 1 } })).toBe('Largo da Feira: 3 veículos disponíveis (2 bicicletas, 1 trotinete)')
    expect(hubLabel({ ...HUB, available: { E_BIKE: 1, E_SCOOTER: 0 } })).toBe('Largo da Feira: 1 veículo disponível (1 bicicleta, 0 trotinetes)')
    expect(hubLabel(OTHER)).toBe('Estação: 0 veículos disponíveis (0 bicicletas, 0 trotinetes)')
  })
})

describe('booking card', () => {
  const booking: Booking= { id: 'b1', vehicleCode: 'EB-001', hubCode: 'HUB-01', status: 'ACTIVE', startAt: minutesFromNow(-2), holdUntil: minutesFromNow(18) }

  test('starting the trip uses the booked vehicle at its hub', async () => {
    const trip= { id: 't1', vehicleCode: 'EB-001', status: 'ACTIVE', startHubCode: 'HUB-01', startedAt: minutesFromNow(0) }
    const server= fakeServer({ 'POST /api/user/trips': { status: 201, body: trip } })
    const onStarted= vi.fn()
    render(<BookingCard booking={booking} hubName="Largo da Feira" onStarted={onStarted} onCancelled={vi.fn()} />)

    expect(screen.getByText(/EB-001/)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Começar viagem' }))

    expect(server.calls[0].body).toEqual({ hubCode: 'HUB-01', vehicleCode: 'EB-001' })
    expect(onStarted).toHaveBeenCalledWith(trip)
  })

  test('cancelling late warns about the fee and reports what was charged', async () => {
    const server= fakeServer({ 'DELETE /api/user/bookings/current': { body: { bookingId: 'b1', vehicleCode: 'EB-001', cancelledAt: minutesFromNow(0), fee: 2.5 } } })
    const onCancelled= vi.fn()
    render(<BookingCard booking={booking} hubName="Largo da Feira" onStarted={vi.fn()} onCancelled={onCancelled} />)

    expect(screen.getByText('Cancelar agora tem custo: já passou o limite de 15 minutos antes do início.')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Cancelar reserva' }))

    expect(server.calls[0].method).toBe('DELETE')
    expect(onCancelled).toHaveBeenCalledWith(expect.objectContaining({ fee: 2.5 }))
  })

  test('a booking that starts later can be cancelled for free', () => {
    fakeServer({})
    render(<BookingCard booking={{ ...booking, startAt: minutesFromNow(120), holdUntil: minutesFromNow(140) }}
      hubName="Largo da Feira" onStarted={vi.fn()} onCancelled={vi.fn()} />)

    expect(screen.queryByText(/tem custo/)).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Começar viagem' })).not.toBeInTheDocument()
  })
})

describe('trip card', () => {
  const trip= { id: 't1', vehicleCode: 'EB-001', status: 'ACTIVE', startHubCode: 'HUB-01', startedAt: minutesFromNow(-12) } as Trip

  test('ending the trip sends the chosen hub and hands over the receipt', async () => {
    const ended= { ...trip, status: 'ENDED', endHubCode: 'HUB-02', finalAmount: 1.8 }
    const server= fakeServer({ 'POST /api/user/trips/current/end': { body: ended } })
    const onEnded= vi.fn()
    render(<TripCard trip={trip} hubs={[HUB, OTHER]} onEnded={onEnded} />)

    expect(screen.getByText(/^12:0\d$/)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Terminar viagem' }))
    await userEvent.selectOptions(screen.getByLabelText('Hub onde deixa o veículo'), 'HUB-02')
    await userEvent.click(screen.getByRole('button', { name: 'Terminar aqui' }))

    expect(server.calls[0].body).toEqual({ hubCode: 'HUB-02' })
    expect(onEnded).toHaveBeenCalledWith(ended)
  })

  test('a full hub keeps the trip going and says why', async () => {
    fakeServer({ 'POST /api/user/trips/current/end': { status: 409, body: { message: 'The hub has no free space. End the trip at another hub.' } } })
    render(<TripCard trip={trip} hubs={[HUB, OTHER]} onEnded={vi.fn()} />)

    await userEvent.click(screen.getByRole('button', { name: 'Terminar viagem' }))
    await userEvent.click(screen.getByRole('button', { name: 'Terminar aqui' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Este hub está cheio. Termine a viagem noutro hub.')
  })

  test('the receipt shows the minutes, the overtime and the total', () => {
    const ended= {
      ...trip, status: 'ENDED', endHubCode: 'HUB-02', endedAt: minutesFromNow(0), billedMinutes: 135, overtimeMinutes: 5,
      pricePerMinute: 0.15, overtimeRatePerMinute: 0.4, normalAmount: 19.5, overtimeAmount: 2, finalAmount: 21.5,
    } as Trip
    render(<Receipt trip={ended} charge={null} onPaid={vi.fn()} onLater={vi.fn()} onClose={vi.fn()} />)

    expect(screen.getByText('135 min')).toBeInTheDocument()
    expect(screen.getByText(/19,50\s€/)).toBeInTheDocument()
    expect(screen.getByText(/2,00\s€/)).toBeInTheDocument()
    expect(screen.getByText(/21,50\s€/)).toBeInTheDocument()
  })
})
