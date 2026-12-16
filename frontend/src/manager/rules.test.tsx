import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import type { ClientRules } from '../api/types'
import { fakeServer } from '../test/http'
import { vehicleName } from '../user/format'
import { Rules } from './Rules'

const RULES: ClientRules= {
  validFrom: '2026-12-01T09:00:00Z',
  maxDurationMinutes: 120,
  overtimeRatePerMinute: 0.4,
  noShowFee: 4,
  rates: [
    { vehicleType: 'E_BIKE', userProfile: 'RESIDENT', pricePerMinute: 0.1 },
    { vehicleType: 'E_BIKE', userProfile: 'TOURIST', pricePerMinute: 0.15 },
    { vehicleType: 'E_SCOOTER', userProfile: 'TOURIST', pricePerMinute: 0.25 },
  ],
}

const price= (type: 'E_BIKE' | 'E_SCOOTER', profile: string) =>
  screen.getByRole('spinbutton', { name: `Preço por minuto, ${vehicleName[type]}, ${profile}` })
const allowed= (type: 'E_BIKE' | 'E_SCOOTER', profile: string) =>
  screen.getByRole('checkbox', { name: `${vehicleName[type]}, ${profile}` })

beforeEach(() => {
  document.cookie= 'XSRF-TOKEN=t; path=/'
})
afterEach(() => vi.unstubAllGlobals())

describe('client rules', () => {
  test('shows the rules in force', async () => {
    fakeServer({ 'GET /api/client/rules': { body: RULES } })
    render(<Rules />)

    expect(await screen.findByRole('heading', { name: 'Regras de utilização' })).toBeInTheDocument()
    expect(screen.getByLabelText('Duração máxima (minutos)')).toHaveValue(120)
    expect(screen.getByLabelText('Preço por minuto do tempo extra (€)')).toHaveValue(0.4)
    expect(screen.getByLabelText('Taxa de não comparência (€)')).toHaveValue(4)
    expect(allowed('E_BIKE', 'Residente')).toBeChecked()
    expect(price('E_BIKE', 'Turista')).toHaveValue(0.15)
    expect(allowed('E_SCOOTER', 'Residente')).not.toBeChecked()
    expect(price('E_SCOOTER', 'Residente')).toBeDisabled()
  })

  test('saves the changed rules and says new bookings use them', async () => {
    const server= fakeServer({
      'GET /api/client/rules': { body: RULES },
      'PUT /api/client/rules': call => ({ body: { ...RULES, ...(call.body as object), validFrom: '2026-12-16T10:00:00Z' } }),
    })
    render(<Rules />)
    const duration= await screen.findByLabelText('Duração máxima (minutos)')

    await userEvent.clear(duration)
    await userEvent.type(duration, '90')
    await userEvent.click(allowed('E_SCOOTER', 'Residente'))
    await userEvent.type(price('E_SCOOTER', 'Residente'), '0.2')
    await userEvent.click(allowed('E_BIKE', 'Residente'))
    await userEvent.click(screen.getByRole('button', { name: 'Guardar regras' }))

    expect(await screen.findByText(/Regras guardadas/)).toBeInTheDocument()
    const put= server.calls.find(call => call.method === 'PUT')
    expect(put?.body).toEqual({
      maxDurationMinutes: 90,
      overtimeRatePerMinute: 0.4,
      noShowFee: 4,
      rates: [
        { vehicleType: 'E_BIKE', userProfile: 'TOURIST', pricePerMinute: 0.15 },
        { vehicleType: 'E_SCOOTER', userProfile: 'RESIDENT', pricePerMinute: 0.2 },
        { vehicleType: 'E_SCOOTER', userProfile: 'TOURIST', pricePerMinute: 0.25 },
      ],
    })
  })

  test('shows the refusal of the server in Portuguese and keeps what was typed', async () => {
    fakeServer({
      'GET /api/client/rules': { body: RULES },
      'PUT /api/client/rules': { status: 400, body: { message: 'Let at least one user profile use one vehicle type.' } },
    })
    render(<Rules />)
    const duration= await screen.findByLabelText('Duração máxima (minutos)')

    await userEvent.clear(duration)
    await userEvent.type(duration, '90')
    await userEvent.click(allowed('E_BIKE', 'Residente'))
    await userEvent.click(allowed('E_BIKE', 'Turista'))
    await userEvent.click(allowed('E_SCOOTER', 'Turista'))
    await userEvent.click(screen.getByRole('button', { name: 'Guardar regras' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Permita pelo menos um tipo de veículo a um perfil de utilizador.')
    expect(duration).toHaveValue(90)
  })

  test('a failed load can be tried again', async () => {
    let failed= false
    fakeServer({
      'GET /api/client/rules': () => {
        if (!failed) {
          failed= true
          return { status: 500 }
        }
        return { body: RULES }
      },
    })
    render(<Rules />)

    await userEvent.click(await screen.findByRole('button', { name: 'Tentar outra vez' }))

    expect(await screen.findByRole('heading', { name: 'Regras de utilização' })).toBeInTheDocument()
  })
})
