import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { AppRoutes } from './App'
import { fakeServer } from './test/http'

const TECHNICIAN= { id: 'a2', name: 'Rui Matos', email: 'rui@penedomove.pt', role: 'TECHNICIAN', clientId: null, status: 'ACTIVE' }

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
  fakeServer({ 'GET /api/auth/me': { body: TECHNICIAN } })
  renderAt('/nada-aqui')

  expect(await screen.findByText('A área de técnico ainda não está disponível.')).toBeInTheDocument()
})

test('areas not built yet still let you sign out', async () => {
  const server= fakeServer({
    'GET /api/auth/me': { body: TECHNICIAN },
    'POST /api/auth/logout': { status: 200 },
  })
  renderAt('/tecnico')

  await userEvent.click(await screen.findByRole('button', { name: 'Terminar sessão' }))

  expect(server.calls.some(call => call.method === 'POST' && call.path === '/api/auth/logout')).toBe(true)
  expect(await screen.findByRole('heading', { name: 'Entrar' })).toBeInTheDocument()
})
