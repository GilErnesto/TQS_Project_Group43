import { useEffect, useState, type FormEvent } from 'react'
import { Link, Navigate, useNavigate } from 'react-router'
import { ApiError, api } from '../api/client'
import type { Client } from '../api/types'
import { AuthLayout } from './AuthLayout'
import { homeOf, useAuth } from './session'

const MESSAGES: Record<number, string>= {
  400: 'Verifique os dados: a palavra-passe precisa de pelo menos 8 caracteres e os termos têm de ser aceites.',
  409: 'Já existe uma conta com este email.',
}

export function RegisterPage() {
  const { account, login }= useAuth()
  const navigate= useNavigate()
  const [clients, setClients]= useState<Client[]>([])
  const [form, setForm]= useState({ name: '', email: '', password: '', residentOfClientId: '', acceptedTerms: false })
  const [error, setError]= useState<string | null>(null)
  const [sending, setSending]= useState(false)

  useEffect(() => {
    api.get<Client[]>('/api/clients').then(setClients, () => setClients([]))
  }, [])

  if (account) {
    return <Navigate to={homeOf[account.role]} replace />
  }

  async function submit(event: FormEvent) {
    event.preventDefault()
    setSending(true)
    setError(null)
    try {
      await api.post('/api/accounts', {
        name: form.name.trim(),
        email: form.email.trim(),
        password: form.password,
        acceptedTerms: form.acceptedTerms,
        residentOfClientId: form.residentOfClientId || null,
      })
      await login(form.email.trim(), form.password)
      navigate('/', { replace: true })
    } catch (e) {
      setError(e instanceof ApiError && MESSAGES[e.status]
        ? MESSAGES[e.status]
        : 'Não foi possível criar a conta. Tente outra vez.')
      setSending(false)
    }
  }

  return (
    <AuthLayout title="Criar conta">
      <form className="form" onSubmit={submit}>
        <label className="field">
          <span>Nome</span>
          <input autoComplete="name" required value={form.name} onChange={e => setForm({ ...form, name: e.target.value })} />
        </label>
        <label className="field">
          <span>Email</span>
          <input type="email" autoComplete="email" required value={form.email}
                 onChange={e => setForm({ ...form, email: e.target.value })} />
        </label>
        <div className="field">
          <label htmlFor="register-password">Palavra-passe</label>
          <input id="register-password" type="password" autoComplete="new-password" required minLength={8}
                 value={form.password} aria-describedby="password-hint"
                 onChange={e => setForm({ ...form, password: e.target.value })} />
          <small id="password-hint">Pelo menos 8 caracteres.</small>
        </div>
        <div className="field">
          <label htmlFor="register-resident">Residente de (opcional)</label>
          <select id="register-resident" value={form.residentOfClientId} aria-describedby="resident-hint"
                  onChange={e => setForm({ ...form, residentOfClientId: e.target.value })}>
            <option value="">Não sou residente</option>
            {clients.map(client => <option key={client.id} value={client.id}>{client.name}</option>)}
          </select>
          <small id="resident-hint">O cliente confirma o pedido antes de dar acesso de residente.</small>
        </div>
        <label className="check">
          <input type="checkbox" required checked={form.acceptedTerms}
                 onChange={e => setForm({ ...form, acceptedTerms: e.target.checked })} />
          <span>Aceito os termos de utilização</span>
        </label>
        {error && <p className="form-error" role="alert">{error}</p>}
        <button className="button primary" type="submit" disabled={sending}>
          {sending ? 'A criar a conta…' : 'Criar conta'}
        </button>
      </form>
      <p className="auth-switch">Já tem conta? <Link to="/entrar">Entrar</Link></p>
    </AuthLayout>
  )
}
