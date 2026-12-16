import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router'
import { afterEach, describe, expect, test, vi } from 'vitest'
import type { Account, Role } from '../api/types'
import { fakeServer } from '../test/http'
import { AuthProvider } from './AuthProvider'
import { LoginPage } from './LoginPage'
import { RequireRole } from './RequireRole'

function account(role: Role): Account {
  return { id: 'a1', name: 'Emma Clarke', email: 'emma@turista.pt', role, clientId: null, status: 'ACTIVE' }
}

function renderAt(path: string) {
  render(
    <MemoryRouter initialEntries={[path]}>
      <AuthProvider>
        <Routes>
          <Route path="/entrar" element={<LoginPage />} />
          <Route path="/" element={<RequireRole role="USER"><p>Mapa do utilizador</p></RequireRole>} />
          <Route path="/tecnico" element={<RequireRole role="TECHNICIAN"><p>Área do técnico</p></RequireRole>} />
        </Routes>
      </AuthProvider>
    </MemoryRouter>,
  )
}

describe('authentication', () => {
  afterEach(() => vi.unstubAllGlobals())

  test('without a session a protected page sends the person to the login', async () => {
    fakeServer({ 'GET /api/auth/me': { status: 401 } })

    renderAt('/')

    expect(await screen.findByRole('heading', { name: 'Entrar' })).toBeInTheDocument()
  })

  test('a session with the right role opens the page', async () => {
    fakeServer({ 'GET /api/auth/me': { body: account('USER') } })

    renderAt('/')

    expect(await screen.findByText('Mapa do utilizador')).toBeInTheDocument()
  })

  test('a session with another role goes to its own area', async () => {
    fakeServer({ 'GET /api/auth/me': { body: account('TECHNICIAN') } })

    renderAt('/')

    expect(await screen.findByText('Área do técnico')).toBeInTheDocument()
  })

  test('logging in opens the area of the role', async () => {
    document.cookie= 'XSRF-TOKEN=t; path=/'
    const server= fakeServer({
      'GET /api/auth/me': { status: 401 },
      'POST /api/auth/login': { body: account('USER') },
    })
    renderAt('/entrar')

    await userEvent.type(await screen.findByLabelText('Email'), 'emma@turista.pt')
    await userEvent.type(screen.getByLabelText('Palavra-passe'), 'correct-horse')
    await userEvent.click(screen.getByRole('button', { name: 'Entrar' }))

    expect(await screen.findByText('Mapa do utilizador')).toBeInTheDocument()
    expect(server.calls.find(call => call.path === '/api/auth/login')?.body)
      .toEqual({ email: 'emma@turista.pt', password: 'correct-horse' })
  })

  test('the role switch fills the demo account of the chosen role and logs in with it', async () => {
    document.cookie= 'XSRF-TOKEN=t; path=/'
    const server= fakeServer({
      'GET /api/auth/me': { status: 401 },
      'POST /api/auth/login': { body: account('USER') },
    })
    renderAt('/entrar')

    const roles= await screen.findByRole('group', { name: 'Entrar como' })
    await userEvent.click(within(roles).getByLabelText('Gestor'))

    expect(screen.getByLabelText('Email')).toHaveValue('gestor@demo.penedomove.pt')
    expect(screen.getByLabelText('Palavra-passe')).toHaveValue('penedomove-demo')
    await userEvent.click(within(roles).getByLabelText('Técnico'))
    expect(screen.getByLabelText('Email')).toHaveValue('tecnico@demo.penedomove.pt')
    await userEvent.click(screen.getByRole('button', { name: 'Entrar' }))
    expect(server.calls.find(call => call.path === '/api/auth/login')?.body)
      .toEqual({ email: 'tecnico@demo.penedomove.pt', password: 'penedomove-demo' })
  })

  test('admin in the role switch leaves the server credentials to be typed', async () => {
    fakeServer({ 'GET /api/auth/me': { status: 401 } })
    renderAt('/entrar')

    const roles= await screen.findByRole('group', { name: 'Entrar como' })
    await userEvent.click(within(roles).getByLabelText('Utilizador'))
    await userEvent.click(within(roles).getByLabelText('Admin'))

    expect(screen.getByLabelText('Email')).toHaveValue('')
    expect(screen.getByLabelText('Palavra-passe')).toHaveValue('')
    expect(screen.getByLabelText('Email')).toHaveFocus()
    expect(screen.getByText('Use o email e a palavra-passe de admin definidos no servidor.')).toBeInTheDocument()
  })

  test('a refused login says so and keeps the person on the form', async () => {
    document.cookie= 'XSRF-TOKEN=t; path=/'
    fakeServer({ 'GET /api/auth/me': { status: 401 }, 'POST /api/auth/login': { status: 401 } })
    renderAt('/entrar')

    await userEvent.type(await screen.findByLabelText('Email'), 'emma@turista.pt')
    await userEvent.type(screen.getByLabelText('Palavra-passe'), 'wrong-password')
    await userEvent.click(screen.getByRole('button', { name: 'Entrar' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Email ou palavra-passe errados.')
    expect(screen.getByLabelText('Email')).toHaveValue('emma@turista.pt')
  })
})
