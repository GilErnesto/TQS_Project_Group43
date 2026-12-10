import { useState, type FormEvent } from 'react'
import { Link, Navigate, useNavigate } from 'react-router'
import { ApiError } from '../api/client'
import { homeOf, useAuth } from './session'
import { AuthLayout } from './AuthLayout'

export function LoginPage() {
  const { account, login }= useAuth()
  const navigate= useNavigate()
  const [email, setEmail]= useState('')
  const [password, setPassword]= useState('')
  const [error, setError]= useState<string | null>(null)
  const [sending, setSending]= useState(false)

  if (account) {
    return <Navigate to={homeOf[account.role]} replace />
  }

  async function submit(event: FormEvent) {
    event.preventDefault()
    setSending(true)
    setError(null)
    try {
      const signedIn= await login(email.trim(), password)
      navigate(homeOf[signedIn.role], { replace: true })
    } catch (e) {
      setError(e instanceof ApiError && e.status === 401
        ? 'Email ou palavra-passe errados.'
        : 'Não foi possível entrar. Verifique a ligação e tente outra vez.')
    } finally {
      setSending(false)
    }
  }

  return (
    <AuthLayout title="Entrar">
      <form className="form" onSubmit={submit}>
        <label className="field">
          <span>Email</span>
          <input type="email" autoComplete="email" required value={email} onChange={e => setEmail(e.target.value)} />
        </label>
        <label className="field">
          <span>Palavra-passe</span>
          <input type="password" autoComplete="current-password" required value={password}
                 onChange={e => setPassword(e.target.value)} />
        </label>
        {error && <p className="form-error" role="alert">{error}</p>}
        <button className="button primary" type="submit" disabled={sending}>
          {sending ? 'A entrar…' : 'Entrar'}
        </button>
      </form>
      <p className="auth-switch">Ainda não tem conta? <Link to="/registo">Criar conta</Link></p>
    </AuthLayout>
  )
}
