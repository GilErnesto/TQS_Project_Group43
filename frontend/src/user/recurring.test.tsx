import { fireEvent, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import type { RecurringBooking } from '../api/types'
import { fakeServer } from '../test/http'
import { RecurringPanel } from './RecurringPanel'

const HUBS= [
  { code: 'HUB-01', clientId: 'c1', name: 'Vila Pouca de Aguiar', lat: 41.5, lon: -7.6, available: { E_BIKE: 3, E_SCOOTER: 0 } },
  { code: 'HUB-02', clientId: 'c1', name: 'Pedras Salgadas', lat: 41.54, lon: -7.6, available: { E_BIKE: 1, E_SCOOTER: 1 } },
]

const ACTIVE: RecurringBooking= {
  id: 'r1', hubCode: 'HUB-02', vehicleType: null, days: ['WEDNESDAY', 'MONDAY'], time: '08:30', timeZone: 'Europe/Lisbon',
  status: 'ACTIVE', nextStartAt: '2026-12-21T08:30:00Z',
}
const PAUSED: RecurringBooking= { ...ACTIVE, id: 'r2', hubCode: 'HUB-01', days: ['FRIDAY'], status: 'PAUSED', nextStartAt: null }

beforeEach(() => {
  document.cookie= 'XSRF-TOKEN=t; path=/'
})
afterEach(() => vi.unstubAllGlobals())

function serverWith(list: RecurringBooking[], extra: Parameters<typeof fakeServer>[0]= {}) {
  return fakeServer({
    'GET /api/user/hubs/map': { body: HUBS },
    'GET /api/user/recurring-bookings': { body: list },
    ...extra,
  })
}

describe('recurring bookings', () => {
  test('lists the weekly bookings with days in week order, hour and state', async () => {
    serverWith([ACTIVE, PAUSED])
    render(<RecurringPanel />)

    const [active, paused]= await screen.findAllByRole('listitem')
    expect(active).toHaveTextContent('HUB-02, qualquer veículo')
    expect(active).toHaveTextContent('Segunda, Quarta, às 08:30')
    expect(active).toHaveTextContent('Ativa')
    expect(active).toHaveTextContent('Próxima:')
    expect(paused).toHaveTextContent('Em pausa')
    expect(paused).not.toHaveTextContent('Próxima:')
  })

  test('says so when there are none', async () => {
    serverWith([])
    render(<RecurringPanel />)

    expect(await screen.findByText('Ainda não tem reservas semanais.')).toBeInTheDocument()
  })

  test('a failed load can be tried again', async () => {
    let failed= false
    fakeServer({
      'GET /api/user/hubs/map': { body: HUBS },
      'GET /api/user/recurring-bookings': () => {
        if (!failed) {
          failed= true
          return { status: 500 }
        }
        return { body: [ACTIVE] }
      },
    })
    render(<RecurringPanel />)

    await userEvent.click(await screen.findByRole('button', { name: 'Tentar outra vez' }))

    expect(await screen.findByRole('listitem')).toHaveTextContent('HUB-02')
  })

  test('creates a weekly booking with the chosen hub, days, time and consent', async () => {
    const server= serverWith([], { 'POST /api/user/recurring-bookings': { status: 201, body: ACTIVE } })
    render(<RecurringPanel />)
    await screen.findByText('Ainda não tem reservas semanais.')

    await userEvent.selectOptions(screen.getByLabelText('Hub'), 'HUB-02')
    await userEvent.click(screen.getByRole('checkbox', { name: 'Segunda' }))
    await userEvent.click(screen.getByRole('checkbox', { name: 'Quarta' }))
    fireEvent.change(screen.getByLabelText('Hora'), { target: { value: '08:30' } })
    await userEvent.click(screen.getByRole('checkbox', { name: /Autorizo/ }))
    await userEvent.click(screen.getByRole('button', { name: 'Criar reserva semanal' }))

    expect(await screen.findByText('Reserva semanal criada.')).toBeInTheDocument()
    const post= server.calls.find(call => call.method === 'POST')
    expect(post?.path).toBe('/api/user/recurring-bookings')
    expect(post?.body).toEqual({
      hubCode: 'HUB-02', vehicleType: null, days: ['MONDAY', 'WEDNESDAY'], time: '08:30', consent: true,
    })
  })

  test('shows the refusal of the server in Portuguese', async () => {
    serverWith([], {
      'POST /api/user/recurring-bookings': { status: 400, body: { message: 'Choose at least one day of the week.' } },
    })
    render(<RecurringPanel />)
    await screen.findByText('Ainda não tem reservas semanais.')

    await userEvent.selectOptions(screen.getByLabelText('Hub'), 'HUB-01')
    fireEvent.change(screen.getByLabelText('Hora'), { target: { value: '07:00' } })
    await userEvent.click(screen.getByRole('button', { name: 'Criar reserva semanal' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Escolha pelo menos um dia da semana.')
  })

  test('pauses an active booking and resumes a paused one', async () => {
    const server= serverWith([ACTIVE, PAUSED], {
      'POST /api/user/recurring-bookings/r1/pause': { body: { ...ACTIVE, status: 'PAUSED' } },
      'POST /api/user/recurring-bookings/r2/resume': { body: { ...PAUSED, status: 'ACTIVE' } },
    })
    render(<RecurringPanel />)
    const [active, paused]= await screen.findAllByRole('listitem')

    await userEvent.click(within(active).getByRole('button', { name: 'Pausar' }))
    await screen.findAllByRole('listitem')
    await userEvent.click(within(paused).getByRole('button', { name: 'Retomar' }))

    await vi.waitFor(() => {
      expect(server.calls.map(call => `${call.method} ${call.path}`)).toEqual(expect.arrayContaining([
        'POST /api/user/recurring-bookings/r1/pause',
        'POST /api/user/recurring-bookings/r2/resume',
      ]))
    })
  })

  test('deletes a booking and reloads the list', async () => {
    const server= serverWith([ACTIVE], { 'DELETE /api/user/recurring-bookings/r1': { status: 204 } })
    render(<RecurringPanel />)
    const [row]= await screen.findAllByRole('listitem')

    await userEvent.click(within(row).getByRole('button', { name: 'Apagar' }))

    await vi.waitFor(() => {
      expect(server.calls.some(call => call.method === 'DELETE' && call.path === '/api/user/recurring-bookings/r1')).toBe(true)
      expect(server.calls.filter(call => call.method === 'GET' && call.path === '/api/user/recurring-bookings')).toHaveLength(2)
    })
  })
})
