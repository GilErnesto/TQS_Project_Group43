import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import type { AdminCharge } from '../api/types'
import { fakeServer } from '../test/http'
import { Refunds } from './Refunds'

const TRIP: AdminCharge= {
  id: 'c1', kind: 'TRIP', amount: 4.5, status: 'PAID', createdAt: '2026-12-10T09:00:00Z', paidAt: '2026-12-10T09:01:00Z',
  userName: 'Ana Reis', userEmail: 'ana@example.com', vehicleCode: 'EB-001', clientName: 'Demo Municipality',
}
const NO_SHOW: AdminCharge= {
  ...TRIP, id: 'c2', kind: 'NO_SHOW', amount: 4, userName: 'Rui Faria', userEmail: 'rui@example.com', vehicleCode: 'ES-004',
}

beforeEach(() => {
  document.cookie= 'XSRF-TOKEN=t; path=/'
})
afterEach(() => vi.unstubAllGlobals())

describe('refunds', () => {
  test('lists the paid charges with who paid, for which vehicle and how much', async () => {
    const server= fakeServer({ 'GET /api/admin/charges': { body: [TRIP, NO_SHOW] } })
    render(<Refunds />)

    const [trip, fee]= await screen.findAllByRole('listitem')
    expect(trip).toHaveTextContent('Viagem, EB-001')
    expect(trip).toHaveTextContent(/4,50\s€/)
    expect(trip).toHaveTextContent('Ana Reis')
    expect(trip).toHaveTextContent('Demo Municipality')
    expect(fee).toHaveTextContent('Taxa de não comparência, ES-004')
    expect(server.calls[0].path).toBe('/api/admin/charges?status=PAID')
  })

  test('says so when there is nothing paid to give back', async () => {
    fakeServer({ 'GET /api/admin/charges': { body: [] } })
    render(<Refunds />)

    expect(await screen.findByText('Não há cobranças pagas para reembolsar.')).toBeInTheDocument()
  })

  test('a failed load can be tried again', async () => {
    let failed= false
    fakeServer({
      'GET /api/admin/charges': () => {
        if (!failed) {
          failed= true
          return { status: 500 }
        }
        return { body: [TRIP] }
      },
    })
    render(<Refunds />)

    await userEvent.click(await screen.findByRole('button', { name: 'Tentar outra vez' }))

    expect(await screen.findByRole('listitem')).toHaveTextContent('EB-001')
  })

  test('refunds one charge after a confirmation, says how much and reloads the list', async () => {
    const server= fakeServer({
      'GET /api/admin/charges': { body: [TRIP, NO_SHOW] },
      'POST /api/admin/charges/c1/refund': {
        body: { id: 'c1', kind: 'TRIP', amount: 4.5, status: 'REFUNDED', refundedAt: '2026-12-16T10:00:00Z' },
      },
    })
    render(<Refunds />)
    const [trip]= await screen.findAllByRole('listitem')

    await userEvent.click(within(trip).getByRole('button', { name: 'Reembolsar' }))
    await userEvent.click(await within(trip).findByRole('button', { name: 'Sim, reembolsar' }))

    expect(await screen.findByText(/Cobrança de 4,50\s€ reembolsada/)).toBeInTheDocument()
    expect(server.calls.some(call => call.method === 'POST' && call.path === '/api/admin/charges/c1/refund')).toBe(true)
    expect(server.calls.filter(call => call.method === 'GET')).toHaveLength(2)
  })

  test('nothing is sent before the confirmation', async () => {
    const server= fakeServer({ 'GET /api/admin/charges': { body: [TRIP] } })
    render(<Refunds />)
    const [trip]= await screen.findAllByRole('listitem')

    await userEvent.click(within(trip).getByRole('button', { name: 'Reembolsar' }))

    expect(server.calls.filter(call => call.method === 'POST')).toHaveLength(0)
  })

  test('shows the refusal of the server in Portuguese on that charge', async () => {
    fakeServer({
      'GET /api/admin/charges': { body: [TRIP] },
      'POST /api/admin/charges/c1/refund': { status: 409, body: { message: 'The charge was already refunded.' } },
    })
    render(<Refunds />)
    const [trip]= await screen.findAllByRole('listitem')

    await userEvent.click(within(trip).getByRole('button', { name: 'Reembolsar' }))
    await userEvent.click(await within(trip).findByRole('button', { name: 'Sim, reembolsar' }))

    expect(await within(trip).findByRole('alert')).toHaveTextContent('Esta cobrança já foi reembolsada.')
  })
})
