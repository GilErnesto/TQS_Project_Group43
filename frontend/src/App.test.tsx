import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { AppRoutes } from './App'
import { fakeServer } from './test/http'

const TECHNICIAN= { id: 'a2', name: 'Sofia Costa', email: 'sofia@penedomove.pt', role: 'TECHNICIAN', clientId: null, status: 'ACTIVE' }
const MANAGER= { id: 'a3', name: 'Carlos Antunes', email: 'carlos@example.com', role: 'CLIENT_MANAGER', clientId: 'c1', status: 'ACTIVE' }
const ADMIN= { id: 'a4', name: 'Rui Matos', email: 'rui@penedomove.pt', role: 'ADMIN', clientId: null, status: 'ACTIVE' }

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

const ADMIN_HOME= {
  'GET /api/admin/clients': { body: [] },
  'GET /api/admin/hubs': { body: [] },
  'GET /api/admin/zone-alerts': { body: [] },
  'GET /api/admin/tickets': {
    body: [{ id: 't1' }, { id: 't2' }],
  },
}

test('an unknown address goes to the home of the session', async () => {
  fakeServer({ 'GET /api/auth/me': { body: ADMIN }, ...ADMIN_HOME })
  renderAt('/nada-aqui')

  expect(await screen.findByRole('heading', { name: 'Clientes' })).toBeInTheDocument()
})

test('the admin lands on the clients, sees overdue tickets in the tabs and can sign out', async () => {
  const server= fakeServer({
    'GET /api/auth/me': { body: ADMIN },
    'POST /api/auth/logout': { status: 200 },
    ...ADMIN_HOME,
  })
  renderAt('/admin')

  expect(await screen.findByRole('link', { name: 'Tickets, 2 atrasados' })).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Clientes' })).toHaveAttribute('aria-current', 'page')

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

test('a client manager lands on the indicators of their organisation and can open the fleet', async () => {
  fakeServer({
    'GET /api/auth/me': { body: MANAGER },
    'GET /api/clients': { body: [{ id: 'c1', name: 'Demo Municipality', type: 'MUNICIPALITY' }] },
    'GET /api/client/resident-requests': {
      body: [{ id: 'r1', accountId: 'u1', name: 'Marta Silva', email: 'marta@example.com', status: 'PENDING', requestedAt: '2026-12-08T10:00:00Z' }],
    },
    'GET /api/client/kpis': { status: 500 },
    'GET /api/client/sla': { status: 500 },
    'GET /api/client/hubs': { body: [] },
    'GET /api/client/vehicles': { body: [] },
  })
  renderAt('/gestor')

  expect(await screen.findByRole('heading', { name: 'Demo Municipality' })).toBeInTheDocument()
  expect(await screen.findByRole('link', { name: 'Residentes, 1 à espera' })).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Indicadores' })).toHaveAttribute('aria-current', 'page')

  await userEvent.click(screen.getByRole('link', { name: 'Frota' }))

  expect(await screen.findByText('A organização ainda não tem veículos registados.')).toBeInTheDocument()
})
