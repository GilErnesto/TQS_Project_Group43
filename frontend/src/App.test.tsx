import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { AppRoutes } from './App'
import { fakeServer } from './test/http'

const TECHNICIAN= { id: 'a2', name: 'Sofia Costa', email: 'sofia@penedomove.pt', role: 'TECHNICIAN', clientId: null, status: 'ACTIVE' }
const MANAGER= { id: 'a3', name: 'Rui Matos', email: 'rui@penedomove.pt', role: 'CLIENT_MANAGER', clientId: 'c1', status: 'ACTIVE' }

function renderAt(path: string) {
  render(
    <MemoryRouter initialEntries={[path]}>
      <AppRoutes />
    </MemoryRouter>,
  )
}

beforeEach(() => {
  document.cookie= 'XSRF-TOKEN=t; path=/'
})
afterEach(() => vi.unstubAllGlobals())

test('without a session the map sends you to sign in', async () => {
  fakeServer({ 'GET /api/auth/me': { status: 401 } })
  renderAt('/')

  expect(await screen.findByRole('heading', { name: 'Entrar' })).toBeInTheDocument()
})

test('an unknown address goes to the home of the session', async () => {
  fakeServer({ 'GET /api/auth/me': { body: MANAGER } })
  renderAt('/nada-aqui')

  expect(await screen.findByText('A área de gestão de cliente ainda não está disponível.')).toBeInTheDocument()
})

test('areas not built yet still let you sign out', async () => {
  const server= fakeServer({
    'GET /api/auth/me': { body: MANAGER },
    'POST /api/auth/logout': { status: 200 },
  })
  renderAt('/gestor')

  await userEvent.click(await screen.findByRole('button', { name: 'Terminar sessão' }))

  expect(server.calls.some(call => call.method === 'POST' && call.path === '/api/auth/logout')).toBe(true)
  expect(await screen.findByRole('heading', { name: 'Entrar' })).toBeInTheDocument()
})

test('a technician lands on the vehicles to repair', async () => {
  fakeServer({
    'GET /api/auth/me': { body: TECHNICIAN },
    'GET /api/technician/vehicles/map': {
      body: [{
        code: 'ES-002', type: 'E_SCOOTER', hubCode: 'HUB-01', lat: 40.64, lon: -8.65,
        lastReadingAt: '2026-12-09T10:00:00Z', faultCode: 'MOTOR', ticket: null,
      }],
    },
    'GET /api/technician/alerts': { body: [] },
  })
  renderAt('/tecnico')

  expect(await screen.findByRole('heading', { name: 'Avarias sem ticket' })).toBeInTheDocument()
  expect(screen.getByRole('button', { name: /ES-002/ })).toBeInTheDocument()
})
