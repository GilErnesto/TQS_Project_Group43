import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import type { Charge, Trip } from '../api/types'
import { fakeServer } from '../test/http'
import { Drawer } from './Drawer'
import { NoticesPanel } from './NoticesPanel'
import { PayButton } from './PayButton'
import { Receipt } from './StatusCards'

function minutesFromNow(minutes: number): string {
  return new Date(Date.now() + minutes * 60_000).toISOString()
}

const CHARGE: Charge= {
  id: 'c1',
  kind: 'TRIP',
  tripId: 't1',
  bookingId: null,
  amount: 4.5,
  status: 'PENDING',
  createdAt: minutesFromNow(-10),
  dueAt: minutesFromNow(20),
}
const PAID: Charge= { ...CHARGE, status: 'PAID' }
const NO_METHOD= { status: 409, body: { message: 'Add a payment method before paying.' } }
const ENDED= {
  id: 't1', vehicleCode: 'EB-001', status: 'ENDED', startHubCode: 'HUB-01', endHubCode: 'HUB-02',
  startedAt: minutesFromNow(-40), endedAt: minutesFromNow(-10), billedMinutes: 30, overtimeMinutes: 0,
  pricePerMinute: 0.15, overtimeRatePerMinute: 0.4, normalAmount: 4.5, overtimeAmount: 0, finalAmount: 4.5,
} as Trip

beforeEach(() => {
  document.cookie= 'XSRF-TOKEN=t; path=/'
})
afterEach(() => vi.unstubAllGlobals())

describe('pay button', () => {
  test('pays the charge with the saved method and tells the caller', async () => {
    const server= fakeServer({ 'POST /api/user/charges/c1/pay': { body: PAID } })
    const onPaid= vi.fn()
    render(<PayButton charge={CHARGE} onPaid={onPaid} />)

    await userEvent.click(screen.getByRole('button', { name: /Pagar\s4,50\s€/ }))

    await vi.waitFor(() => expect(onPaid).toHaveBeenCalledWith(PAID))
    expect(server.calls[0]).toMatchObject({ method: 'POST', path: '/api/user/charges/c1/pay' })
    expect(server.calls[0].headers['x-xsrf-token']).toBe('t')
  })

  test('without a payment method it asks for one in a dialog and pays once it is saved', async () => {
    let saved= false
    const server= fakeServer({
      'GET /api/user/payment-method': () => saved ? { body: { type: 'MB_WAY' } } : { status: 404 },
      'PUT /api/user/payment-method': () => {
        saved= true
        return { body: { type: 'MB_WAY', label: 'MB WAY ••• 789', createdAt: minutesFromNow(0) } }
      },
      'POST /api/user/charges/c1/pay': () => saved ? { body: PAID } : NO_METHOD,
    })
    const onPaid= vi.fn()
    render(<PayButton charge={CHARGE} onPaid={onPaid} />)

    await userEvent.click(screen.getByRole('button', { name: /Pagar\s4,50\s€/ }))

    const dialog= await screen.findByRole('dialog', { name: 'Adicionar método de pagamento' })
    expect(within(dialog).getByText(/Adicione um método de pagamento para pagar 4,50\s€\./)).toBeInTheDocument()
    expect(onPaid).not.toHaveBeenCalled()
    await userEvent.click(await within(dialog).findByLabelText('MB WAY'))
    await userEvent.type(within(dialog).getByLabelText('Número de telemóvel'), '912 345 789')
    await userEvent.click(within(dialog).getByRole('button', { name: 'Guardar e pagar' }))

    await vi.waitFor(() => expect(onPaid).toHaveBeenCalledWith(PAID))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(server.calls.filter(call => call.method === 'POST')).toHaveLength(2)
  })

  test('a refused payment says so and the button stays for another try', async () => {
    fakeServer({
      'POST /api/user/charges/c1/pay': {
        status: 422,
        body: { message: 'The payment was refused. Try again or change the payment method.' },
      },
    })
    const onPaid= vi.fn()
    render(<PayButton charge={CHARGE} onPaid={onPaid} />)

    await userEvent.click(screen.getByRole('button', { name: /Pagar\s4,50\s€/ }))

    expect(await screen.findByRole('alert')).toHaveTextContent('O pagamento foi recusado. Tente outra vez ou mude o método de pagamento.')
    expect(onPaid).not.toHaveBeenCalled()
    expect(screen.getByRole('button', { name: /Pagar\s4,50\s€/ })).toBeEnabled()
  })
})

describe('receipt', () => {
  test('offers to pay now or later', async () => {
    const onLater= vi.fn()
    render(<Receipt trip={ENDED} charge={CHARGE} onPaid={vi.fn()} onLater={onLater} onClose={vi.fn()} />)

    expect(screen.getByRole('button', { name: /Pagar\s4,50\s€/ })).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Pagar mais tarde' }))

    expect(onLater).toHaveBeenCalled()
  })

  test('paying now confirms and unblocks the next booking', async () => {
    fakeServer({ 'POST /api/user/charges/c1/pay': { body: PAID } })
    const onPaid= vi.fn()
    render(<Receipt trip={ENDED} charge={CHARGE} onPaid={onPaid} onLater={vi.fn()} onClose={vi.fn()} />)

    await userEvent.click(screen.getByRole('button', { name: /Pagar\s4,50\s€/ }))

    expect(await screen.findByText('Pagamento feito. Já pode reservar outra vez.')).toBeInTheDocument()
    expect(onPaid).toHaveBeenCalledWith(PAID)
    expect(screen.queryByRole('button', { name: 'Pagar mais tarde' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Fechar' })).toBeInTheDocument()
  })

  test('without a charge to pay it only closes and says the payment method was charged', () => {
    render(<Receipt trip={ENDED} charge={null} onPaid={vi.fn()} onLater={vi.fn()} onClose={vi.fn()} />)

    expect(screen.queryByRole('button', { name: /Pagar/ })).not.toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('Valor cobrado ao seu método de pagamento.')
    expect(screen.getByRole('button', { name: 'Fechar' })).toBeInTheDocument()
  })

  test('a trip that cost nothing has no charge to mention', () => {
    render(<Receipt trip={{ ...ENDED, finalAmount: 0 }} charge={null} onPaid={vi.fn()} onLater={vi.fn()} onClose={vi.fn()} />)

    expect(screen.queryByRole('status')).not.toBeInTheDocument()
  })
})

describe('notices panel', () => {
  test('shows what is left to pay above the notifications, each with its pay button', async () => {
    fakeServer({
      'GET /api/user/notifications': {
        body: [{ id: 'n1', type: 'ZONE_EXIT', message: 'Saiu da zona permitida.', createdAt: minutesFromNow(-30), readAt: null }],
      },
    })
    render(<NoticesPanel charges={[CHARGE]} onPaid={vi.fn()} />)

    const owed= screen.getByRole('region', { name: 'Por pagar' })
    expect(within(owed).getByText('Viagem terminada')).toBeInTheDocument()
    expect(within(owed).getByText(/Pague até às/)).toBeInTheDocument()
    expect(within(owed).getByText(/Até pagar, não pode reservar nem começar viagens\./)).toBeInTheDocument()
    expect(within(owed).getByRole('button', { name: /Pagar\s4,50\s€/ })).toBeInTheDocument()
    expect(await screen.findByText('Saiu da zona permitida.')).toBeInTheDocument()
  })

  test('a charge past its deadline says so', () => {
    fakeServer({ 'GET /api/user/notifications': { body: [] } })
    render(<NoticesPanel charges={[{ ...CHARGE, dueAt: minutesFromNow(-5) }]} onPaid={vi.fn()} />)

    expect(screen.getByText('Prazo ultrapassado.')).toBeInTheDocument()
  })

  test('a no-show fee is named as such', () => {
    fakeServer({ 'GET /api/user/notifications': { body: [] } })
    render(<NoticesPanel charges={[{ ...CHARGE, kind: 'NO_SHOW', tripId: null, bookingId: 'b1', amount: 1.5 }]} onPaid={vi.fn()} />)

    expect(screen.getByText('Reserva não usada')).toBeInTheDocument()
  })

  test('with nothing to pay it says so', async () => {
    fakeServer({ 'GET /api/user/notifications': { body: [] } })
    render(<NoticesPanel charges={[]} onPaid={vi.fn()} />)

    expect(screen.getByText('Não tem pagamentos em falta.')).toBeInTheDocument()
    expect(await screen.findByText('Não tem avisos.')).toBeInTheDocument()
  })

  test('paying a charge tells the caller', async () => {
    fakeServer({
      'GET /api/user/notifications': { body: [] },
      'POST /api/user/charges/c1/pay': { body: PAID },
    })
    const onPaid= vi.fn()
    render(<NoticesPanel charges={[CHARGE]} onPaid={onPaid} />)

    await userEvent.click(screen.getByRole('button', { name: /Pagar\s4,50\s€/ }))

    await vi.waitFor(() => expect(onPaid).toHaveBeenCalledWith(PAID))
  })
})

describe('drawer on the right', () => {
  test('opens on its single section, without a way back to a menu', () => {
    render(<Drawer side="right" sections={[{ id: 'notices', title: 'Avisos', content: <p>Conteúdo</p> }]} initial="notices" onClose={vi.fn()} />)

    const drawer= screen.getByRole('dialog', { name: 'Avisos' })
    expect(drawer).toHaveClass('right')
    expect(within(drawer).getByText('Conteúdo')).toBeInTheDocument()
    expect(within(drawer).queryByRole('button', { name: 'Voltar' })).not.toBeInTheDocument()
  })

  test('the menu on the left keeps its way back', async () => {
    render(<Drawer sections={[{ id: 'a', title: 'Perfil', content: <p>Ola</p> }, { id: 'b', title: 'Reservas', content: <p>Rs</p> }]} initial={null} onClose={vi.fn()} />)

    await userEvent.click(screen.getByRole('button', { name: 'Perfil' }))

    expect(screen.getByRole('button', { name: 'Voltar' })).toBeInTheDocument()
    expect(screen.getByRole('dialog')).not.toHaveClass('right')
  })
})
