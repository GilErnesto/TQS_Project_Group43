import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import { fakeServer } from '../test/http'
import { AuthProvider } from './AuthProvider'
import { RegisterPage } from './RegisterPage'
import { SetPasswordPage } from './SetPasswordPage'

const CLIENTS= [{ id: 'c1', name: 'Demo Municipality', type: 'MUNICIPALITY' }]
const EMMA= { id: 'a1', name: 'Emma Clarke', email: 'emma@turista.pt', role: 'USER', clientId: null, status: 'ACTIVE' }

function renderAt(path: string) {
  render(
    <MemoryRouter initialEntries={[path]}>
      <AuthProvider>
        <Routes>
          <Route path="/registo" element={<RegisterPage />} />
          <Route path="/set-password" element={<SetPasswordPage />} />
          <Route path="/entrar" element={<p>Página de entrada</p>} />
          <Route path="/" element={<p>Mapa do utilizador</p>} />
        </Routes>
      </AuthProvider>
    </MemoryRouter>,
  )
}

describe('registration', () => {
  beforeEach(() => {
    document.cookie= 'XSRF-TOKEN=t; path=/'
  })
  afterEach(() => vi.unstubAllGlobals())

  test('creating an account as a resident sends the form and opens the map', async () => {
    const server= fakeServer({
      'GET /api/auth/me': { status: 401 },
      'GET /api/clients': { body: CLIENTS },
      'POST /api/accounts': { status: 201, body: EMMA },
      'POST /api/auth/login': { body: EMMA },
    })
    renderAt('/registo')

    await userEvent.type(await screen.findByLabelText('Nome'), 'Emma Clarke')
    await userEvent.type(screen.getByLabelText('Email'), 'emma@turista.pt')
    await userEvent.type(screen.getByLabelText('Palavra-passe'), 'correct-horse')
    await userEvent.selectOptions(await screen.findByLabelText('Residente de (opcional)'), 'c1')
    await userEvent.click(screen.getByLabelText('Aceito os termos de utilização'))
    await userEvent.click(screen.getByRole('button', { name: 'Criar conta' }))

    expect(await screen.findByText('Mapa do utilizador')).toBeInTheDocument()
    expect(server.calls.find(call => call.path === '/api/accounts')?.body).toEqual({
      name: 'Emma Clarke',
      email: 'emma@turista.pt',
      password: 'correct-horse',
      acceptedTerms: true,
      residentOfClientId: 'c1',
    })
  })

  test('an email already in use is reported next to the form', async () => {
    fakeServer({
      'GET /api/auth/me': { status: 401 },
      'GET /api/clients': { body: CLIENTS },
      'POST /api/accounts': { status: 409, body: { message: 'An account with this email already exists.' } },
    })
    renderAt('/registo')

    await userEvent.type(await screen.findByLabelText('Nome'), 'Emma Clarke')
    await userEvent.type(screen.getByLabelText('Email'), 'emma@turista.pt')
    await userEvent.type(screen.getByLabelText('Palavra-passe'), 'correct-horse')
    await userEvent.click(screen.getByLabelText('Aceito os termos de utilização'))
    await userEvent.click(screen.getByRole('button', { name: 'Criar conta' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Já existe uma conta com este email.')
  })
})

describe('password setup', () => {
  beforeEach(() => {
    document.cookie= 'XSRF-TOKEN=t; path=/'
  })
  afterEach(() => vi.unstubAllGlobals())

  test('the invited person sees their name, sets a password and goes to the login', async () => {
    const server= fakeServer({
      'GET /api/auth/me': { status: 401 },
      'GET /api/auth/password-setup/tok-1': { body: { name: 'Sofia Costa', email: 'sofia@penedomove.pt' } },
      'POST /api/auth/password-setup': { status: 204 },
    })
    renderAt('/set-password?token=tok-1')

    expect(await screen.findByText(/Sofia Costa/)).toBeInTheDocument()
    await userEvent.type(screen.getByLabelText('Nova palavra-passe'), 'correct-horse')
    await userEvent.click(screen.getByRole('button', { name: 'Guardar palavra-passe' }))

    expect(await screen.findByText('Página de entrada')).toBeInTheDocument()
    expect(server.calls.find(call => call.method === 'POST')?.body).toEqual({ token: 'tok-1', password: 'correct-horse' })
  })

  test('an expired or used link explains what to do', async () => {
    fakeServer({ 'GET /api/auth/me': { status: 401 }, 'GET /api/auth/password-setup/old': { status: 410 } })
    renderAt('/set-password?token=old')

    expect(await screen.findByRole('alert'))
      .toHaveTextContent('Este link já expirou ou já foi usado. Peça um novo convite ao administrador.')
  })

  test('a link without a token is not valid', async () => {
    fakeServer({ 'GET /api/auth/me': { status: 401 } })
    renderAt('/set-password')

    expect(await screen.findByRole('alert')).toHaveTextContent('Este link não é válido.')
  })
})
