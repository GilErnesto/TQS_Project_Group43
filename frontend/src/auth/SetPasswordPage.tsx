import { useEffect, useState, type FormEvent } from 'react'
import { useNavigate, useSearchParams } from 'react-router'
import { ApiError, api } from '../api/client'
import { AuthLayout } from './AuthLayout'

const LINK_ERRORS: Record<number, string>= {
  404: 'Este link não é válido.',
  410: 'Este link já expirou ou já foi usado. Peça um novo convite ao administrador.',
}

export function SetPasswordPage() {
  const [params]= useSearchParams()
  const token= params.get('token')
  const navigate= useNavigate()
  const [invited, setInvited]= useState<{ name: string; email: string } | null>(null)
  const [linkError, setLinkError]= useState<string | null>(token ? null : LINK_ERRORS[404])
  const [password, setPassword]= useState('')
  const [error, setError]= useState<string | null>(null)
  const [sending, setSending]= useState(false)

  useEffect(() => {
    if (!token) {
      return
    }
    api.get<{ name: string; email: string }>(`/api/auth/password-setup/${encodeURIComponent(token)}`)
      .then(setInvited, (e: unknown) => setLinkError(
        e instanceof ApiError && LINK_ERRORS[e.status] ? LINK_ERRORS[e.status] : 'Não foi possível abrir o convite.'))
  }, [token])

  async function submit(event: FormEvent) {
    event.preventDefault()
    setSending(true)
    setError(null)
    try {
      await api.post('/api/auth/password-setup', { token, password })
      navigate('/entrar', { replace: true })
    } catch (e) {
      setError(e instanceof ApiError && e.status === 400
        ? 'A palavra-passe precisa de pelo menos 8 caracteres.'
        : 'Não foi possível guardar a palavra-passe. Tente outra vez.')
      setSending(false)
    }
  }

  return (
    <AuthLayout title="Definir palavra-passe">
      {linkError && <p className="form-error" role="alert">{linkError}</p>}
      {!linkError && !invited && <p role="status">A abrir o convite…</p>}
      {invited && (
        <form className="form" onSubmit={submit}>
          <p>Olá, {invited.name}. Escolha a palavra-passe da conta {invited.email}.</p>
          <label className="field">
            <span>Nova palavra-passe</span>
            <input type="password" autoComplete="new-password" required minLength={8} value={password}
                   onChange={e => setPassword(e.target.value)} />
          </label>
          {error && <p className="form-error" role="alert">{error}</p>}
          <button className="button primary" type="submit" disabled={sending}>
            {sending ? 'A guardar…' : 'Guardar palavra-passe'}
          </button>
        </form>
      )}
    </AuthLayout>
  )
}
