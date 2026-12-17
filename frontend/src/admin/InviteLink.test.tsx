import { render, screen } from '@testing-library/react'
import { afterEach, describe, expect, test, vi } from 'vitest'
import type { SentEmail } from '../api/types'
import { fakeServer } from '../test/http'
import { InviteLink } from './InviteLink'

const LINK= 'http://localhost:5173/set-password?token=abc_DEF-123'
const EMAIL: SentEmail= {
  to: 'luis@org.test',
  subject: 'Set your PenedoMove password',
  body: `Set your password: ${LINK}`,
  link: LINK,
}

afterEach(() => vi.unstubAllGlobals())

describe('invite link', () => {
  test('shows the link of the email sent to the new account and opens it in a new tab', async () => {
    const { calls }= fakeServer({ 'GET /api/admin/sent-emails': { body: [EMAIL] } })
    render(<InviteLink email="luis@org.test" />)

    expect(await screen.findByLabelText('Ligação')).toHaveValue(LINK)
    const open= screen.getByRole('link', { name: 'Abrir ligação' })
    expect(open).toHaveAttribute('href', LINK)
    expect(open).toHaveAttribute('target', '_blank')
    expect(calls[0].path).toBe('/api/admin/sent-emails?to=luis%40org.test')
  })

  test('says so when the email has no link', async () => {
    fakeServer({ 'GET /api/admin/sent-emails': { body: [{ ...EMAIL, link: null }] } })
    render(<InviteLink email="luis@org.test" />)

    expect(await screen.findByText('Este email não traz nenhuma ligação.')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Abrir ligação' })).toBeNull()
  })

  test('says so when no email was sent to the address', async () => {
    fakeServer({ 'GET /api/admin/sent-emails': { body: [] } })
    render(<InviteLink email="luis@org.test" />)

    expect(await screen.findByText('Este email não traz nenhuma ligação.')).toBeInTheDocument()
  })

  test('shows an error with a retry when the emails cannot be read', async () => {
    fakeServer({ 'GET /api/admin/sent-emails': { status: 500, body: { message: 'boom' } } })
    render(<InviteLink email="luis@org.test" />)

    expect(await screen.findByRole('alert')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Tentar outra vez' })).toBeInTheDocument()
  })

  test('shows a loading note while the email is read', () => {
    fakeServer({ 'GET /api/admin/sent-emails': { body: [EMAIL] } })
    render(<InviteLink email="luis@org.test" />)

    expect(screen.getByRole('status')).toHaveTextContent('A carregar o email enviado')
  })
})
