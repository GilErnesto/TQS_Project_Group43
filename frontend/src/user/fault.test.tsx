import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import type { Trip } from '../api/types'
import { fakeServer } from '../test/http'
import { FaultReport } from './FaultReport'
import { Receipt, TripCard } from './StatusCards'

const ENDED= {
  id: 't1', vehicleCode: 'EB-007', status: 'ENDED', startHubCode: 'HUB-01', endHubCode: 'HUB-02',
  startedAt: '2026-12-09T10:00:00Z', endedAt: '2026-12-09T10:30:00Z', billedMinutes: 30, overtimeMinutes: 0,
  pricePerMinute: 0.15, overtimeRatePerMinute: 0.4, normalAmount: 4.5, overtimeAmount: 0, finalAmount: 4.5,
} as Trip
const TICKET= {
  id: 'k1', vehicleCode: 'EB-007', hubCode: 'HUB-02', faultCode: 'BRAKE', severity: 'BLOCKING', status: 'OPEN',
  openedAt: '2026-12-09T10:31:00Z', slaDeadline: '2026-12-10T10:31:00Z',
}

beforeEach(() => {
  document.cookie= 'XSRF-TOKEN=t; path=/'
})
afterEach(() => vi.unstubAllGlobals())

describe('fault report', () => {
  test('starts closed and opens a form for the vehicle of the trip', async () => {
    render(<FaultReport vehicleCode="EB-007" />)

    expect(screen.queryByRole('form')).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Reportar avaria' }))

    expect(screen.getByRole('form', { name: 'Reportar avaria do EB-007' })).toBeInTheDocument()
    expect(screen.getByLabelText('Tipo de avaria')).toBeInTheDocument()
    expect(screen.getByLabelText('Não dá para andar')).toBeInTheDocument()
    expect(screen.getByLabelText('Dá para andar, mas tem uma avaria')).toBeInTheDocument()
  })

  test('sends the trip, the fault and how bad it is, then confirms', async () => {
    const server= fakeServer({ 'POST /api/user/faults': { status: 201, body: TICKET } })
    const onReported= vi.fn()
    render(<FaultReport vehicleCode="EB-007" onReported={onReported} />)

    await userEvent.click(screen.getByRole('button', { name: 'Reportar avaria' }))
    await userEvent.selectOptions(screen.getByLabelText('Tipo de avaria'), 'BRAKE')
    await userEvent.click(screen.getByLabelText('Não dá para andar'))
    await userEvent.click(screen.getByRole('button', { name: 'Enviar reporte' }))

    expect(await screen.findByRole('status')).toHaveTextContent('Avaria reportada. A manutenção já foi avisada e o EB-007 fica fora de serviço. Termine a viagem num hub quando puder.')
    expect(server.calls[0]).toMatchObject({ method: 'POST', path: '/api/user/faults' })
    expect(server.calls[0].body).toEqual({ faultCode: 'BRAKE', severity: 'BLOCKING' })
    expect(server.calls[0].headers['x-xsrf-token']).toBe('t')
    expect(onReported).toHaveBeenCalledWith(TICKET)
    expect(screen.queryByRole('button', { name: 'Reportar avaria' })).not.toBeInTheDocument()
  })

  test('a vehicle that already has a ticket says so, in Portuguese, and the form stays', async () => {
    fakeServer({ 'POST /api/user/faults': { status: 409, body: { message: 'The vehicle already has an open ticket: k1' } } })
    render(<FaultReport vehicleCode="EB-007" />)

    await userEvent.click(screen.getByRole('button', { name: 'Reportar avaria' }))
    await userEvent.selectOptions(screen.getByLabelText('Tipo de avaria'), 'MOTOR')
    await userEvent.click(screen.getByLabelText('Dá para andar, mas tem uma avaria'))
    await userEvent.click(screen.getByRole('button', { name: 'Enviar reporte' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Este veículo já tem um ticket aberto.')
    expect(screen.getByRole('button', { name: 'Enviar reporte' })).toBeEnabled()
  })

  test('cancel closes the form without sending anything', async () => {
    const server= fakeServer({})
    render(<FaultReport vehicleCode="EB-007" />)

    await userEvent.click(screen.getByRole('button', { name: 'Reportar avaria' }))
    await userEvent.click(screen.getByRole('button', { name: 'Cancelar' }))

    expect(screen.queryByRole('form')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Reportar avaria' })).toBeInTheDocument()
    expect(server.calls).toHaveLength(0)
  })

  test('the card of the trip in progress offers it for its vehicle', () => {
    render(<TripCard trip={{ ...ENDED, status: 'ACTIVE', endHubCode: null, endedAt: null }} hubs={[]} onEnded={vi.fn()} />)

    expect(screen.getByRole('button', { name: 'Reportar avaria' })).toBeInTheDocument()
  })

  test('the receipt of a trip that ended no longer offers it', () => {
    render(<Receipt trip={ENDED} charge={null} onPaid={vi.fn()} onLater={vi.fn()} onClose={vi.fn()} />)

    expect(screen.queryByRole('button', { name: 'Reportar avaria' })).not.toBeInTheDocument()
  })
})
