import { fireEvent, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import { fakeServer } from '../test/http'
import { currentMonth } from './format'
import { HistoryPanel } from './HistoryPanel'
import { PaymentPanel } from './PaymentPanel'

beforeEach(() => {
  document.cookie= 'XSRF-TOKEN=t; path=/'
})
afterEach(() => vi.unstubAllGlobals())

const EMPTY_MONTH= { trips: [], noShowFees: [], tripCount: 0, tripsTotal: 0, noShowFeesTotal: 0, totalCharged: 0 }

const NOVEMBER= {
  month: '2026-11',
  tripCount: 2,
  tripsTotal: 7.8,
  noShowFees: [{ bookingId: 'b1', vehicleCode: 'EB-003', hubCode: 'HUB-01', chargedAt: '2026-11-10T09:20:00Z', amount: 2 }],
  noShowFeesTotal: 2,
  totalCharged: 9.8,
  trips: [
    { id: 't2', vehicleCode: 'ES-002', startHubCode: 'HUB-02', endHubCode: 'HUB-01', startedAt: '2026-11-25T18:00:00Z', endedAt: '2026-11-25T18:30:00Z', billedMinutes: 30, vehicleType: 'E_SCOOTER', overtimeMinutes: 1, overtimeAmount: 0.3, finalAmount: 4.8 },
    { id: 't1', vehicleCode: 'EB-001', startHubCode: 'HUB-01', endHubCode: 'HUB-02', startedAt: '2026-11-03T08:00:00Z', endedAt: '2026-11-03T08:20:00Z', billedMinutes: 20, vehicleType: 'E_BIKE', overtimeMinutes: 0, overtimeAmount: 0, finalAmount: 3 },
  ],
}

describe('history', () => {
  test('opens on the current month', async () => {
    const server= fakeServer({ 'GET /api/user/trips': { body: { ...EMPTY_MONTH, month: currentMonth() } } })
    render(<HistoryPanel />)

    expect(await screen.findByText('Não fez viagens neste mês.')).toBeInTheDocument()
    expect(server.calls[0].path).toBe(`/api/user/trips?month=${currentMonth()}`)
  })

  test('a chosen month lists its trips with the totals', async () => {
    const server= fakeServer({
      'GET /api/user/trips': call => (call.path.endsWith('2026-11') ? { body: NOVEMBER } : { body: { ...EMPTY_MONTH, month: currentMonth() } }),
    })
    render(<HistoryPanel />)
    await screen.findByText('Não fez viagens neste mês.')

    fireEvent.change(screen.getByLabelText('Mês'), { target: { value: '2026-11' } })

    expect(await screen.findByText('2 viagens e 1 taxa de não comparência, 9,80 € no total')).toBeInTheDocument()
    expect(screen.getByText('HUB-02 para HUB-01')).toBeInTheDocument()
    expect(screen.getByText(/30 min, ES-002/)).toBeInTheDocument()
    expect(screen.getByText('Taxa de não comparência, EB-003')).toBeInTheDocument()
    expect(screen.getByText('2,00 €')).toBeInTheDocument()
    expect(server.calls.at(-1)?.path).toBe('/api/user/trips?month=2026-11')
  })

  test('a failed load says so', async () => {
    fakeServer({ 'GET /api/user/trips': { status: 500 } })
    render(<HistoryPanel />)

    expect(await screen.findByRole('alert')).toHaveTextContent('O servidor não respondeu como esperado. Tente outra vez.')
  })
})

describe('payments', () => {
  test('shows the method on file and can remove it', async () => {
    const server= fakeServer({
      'GET /api/user/payment-method': { body: { type: 'CARD', label: 'Visa •••• 4242', createdAt: '2026-12-01T10:00:00Z' } },
      'DELETE /api/user/payment-method': { status: 204 },
    })
    render(<PaymentPanel />)

    expect(await screen.findByText('Visa •••• 4242')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Remover' }))

    expect(server.calls.at(-1)?.method).toBe('DELETE')
    expect(await screen.findByText('Ainda não tem método de pagamento. Precisa de um para reservar.')).toBeInTheDocument()
  })

  test('registers an MB WAY number', async () => {
    const server= fakeServer({
      'GET /api/user/payment-method': { status: 404, body: { message: 'No payment method registered.' } },
      'PUT /api/user/payment-method': { body: { type: 'MB_WAY', label: 'MB WAY •••• 678', createdAt: '2026-12-08T10:00:00Z' } },
    })
    render(<PaymentPanel />)

    await userEvent.click(await screen.findByLabelText('MB WAY'))
    await userEvent.type(screen.getByLabelText('Número de telemóvel'), '912345678')
    await userEvent.click(screen.getByRole('button', { name: 'Guardar MB WAY' }))

    expect(server.calls.at(-1)?.body).toEqual({ type: 'MB_WAY', phoneNumber: '912345678' })
    expect(await screen.findByText('MB WAY •••• 678')).toBeInTheDocument()
  })

  test('registers a card with its expiry and CVC', async () => {
    const server= fakeServer({
      'GET /api/user/payment-method': { status: 404 },
      'PUT /api/user/payment-method': { body: { type: 'CARD', label: 'Visa •••• 4242', createdAt: '2026-12-08T10:00:00Z' } },
    })
    render(<PaymentPanel />)

    await userEvent.type(await screen.findByLabelText('Número do cartão'), '4242 4242 4242 4242')
    await userEvent.type(screen.getByLabelText('Mês'), '12')
    await userEvent.type(screen.getByLabelText('Ano'), '2030')
    await userEvent.type(screen.getByLabelText('CVC'), '123')
    await userEvent.click(screen.getByRole('button', { name: 'Guardar cartão' }))

    expect(server.calls.at(-1)?.body).toEqual({ type: 'CARD', cardNumber: '4242424242424242', expiryMonth: '12', expiryYear: '2030', cvc: '123' })
  })

  test('a declined card shows the reason and keeps the form', async () => {
    fakeServer({
      'GET /api/user/payment-method': { status: 404 },
      'PUT /api/user/payment-method': { status: 422, body: { message: 'The card was declined by the payment sandbox.' } },
    })
    render(<PaymentPanel />)

    await userEvent.type(await screen.findByLabelText('Número do cartão'), '4000000000000002')
    await userEvent.type(screen.getByLabelText('Mês'), '12')
    await userEvent.type(screen.getByLabelText('Ano'), '2030')
    await userEvent.type(screen.getByLabelText('CVC'), '123')
    await userEvent.click(screen.getByRole('button', { name: 'Guardar cartão' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('O cartão foi recusado.')
    expect(screen.getByLabelText('Número do cartão')).toHaveValue('4000000000000002')
  })
})
