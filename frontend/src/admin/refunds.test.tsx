import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import { fakeServer } from '../test/http'
import { Refunds } from './Refunds'

const CHARGE_ID= '5d0f6c1e-2b7a-4c35-9a53-1f6d2b0e8a11'

beforeEach(() => {
  document.cookie= 'XSRF-TOKEN=t; path=/'
})
afterEach(() => vi.unstubAllGlobals())

async function refund(id: string) {
  await userEvent.type(screen.getByLabelText('Identificador da cobrança'), id)
  await userEvent.click(screen.getByRole('button', { name: 'Reembolsar cobrança' }))
  await userEvent.click(await screen.findByRole('button', { name: 'Sim, reembolsar' }))
}

describe('refunds', () => {
  test('cannot start without a charge id', () => {
    fakeServer({})
    render(<Refunds />)

    expect(screen.getByRole('button', { name: 'Reembolsar cobrança' })).toBeDisabled()
  })

  test('refunds the charge after a confirmation and says how much', async () => {
    const server= fakeServer({
      [`POST /api/admin/charges/${CHARGE_ID}/refund`]: {
        body: { id: CHARGE_ID, kind: 'TRIP', amount: 4.5, status: 'REFUNDED', refundedAt: '2026-12-16T10:00:00Z' },
      },
    })
    render(<Refunds />)

    await refund(` ${CHARGE_ID} `)

    expect(await screen.findByText(/Cobrança de 4,50\s€ reembolsada/)).toBeInTheDocument()
    expect(server.calls.at(-1)?.method).toBe('POST')
    expect(server.calls.at(-1)?.path).toBe(`/api/admin/charges/${CHARGE_ID}/refund`)
    expect(screen.getByLabelText('Identificador da cobrança')).toHaveValue('')
  })

  test('nothing is sent before the confirmation', async () => {
    const server= fakeServer({})
    render(<Refunds />)

    await userEvent.type(screen.getByLabelText('Identificador da cobrança'), CHARGE_ID)
    await userEvent.click(screen.getByRole('button', { name: 'Reembolsar cobrança' }))

    expect(server.calls).toHaveLength(0)
  })

  test('shows the refusal of the server in Portuguese', async () => {
    fakeServer({
      [`POST /api/admin/charges/${CHARGE_ID}/refund`]: { status: 409, body: { message: 'The charge was already refunded.' } },
    })
    render(<Refunds />)

    await refund(CHARGE_ID)

    expect(await screen.findByRole('alert')).toHaveTextContent('Esta cobrança já foi reembolsada.')
  })
})
