import { useEffect, useState, type FormEvent } from 'react'
import { api, messageOf } from '../api/client'
import type { Account, Client, ResidentRequest } from '../api/types'
import { dayAndTime } from './format'

const statusName: Record<ResidentRequest['status'], string>= {
  PENDING: 'à espera de resposta',
  APPROVED: 'aprovado',
  REJECTED: 'recusado',
}

type Load= { state: 'loading' } | { state: 'error'; message: string } | { state: 'ready'; clients: Client[]; requests: ResidentRequest[] }

export function ProfilePanel({ account }: { account: Account }) {
  const [load, setLoad]= useState<Load>({ state: 'loading' })
  const [clientId, setClientId]= useState('')
  const [sending, setSending]= useState(false)
  const [error, setError]= useState<string | null>(null)

  useEffect(() => {
    Promise.all([api.get<Client[]>('/api/clients'), api.get<ResidentRequest[]>('/api/user/resident-requests')])
      .then(([clients, requests]) => setLoad({ state: 'ready', clients, requests }))
      .catch(e => setLoad({ state: 'error', message: messageOf(e) }))
  }, [])

  if (load.state !== 'ready') {
    return (
      <div className="form">
        <Identity account={account} />
        {load.state === 'loading'
          ? <p className="muted" role="status">A carregar os pedidos de residente…</p>
          : <p className="form-error" role="alert">{load.message}</p>}
      </div>
    )
  }

  const { clients, requests }= load
  const nameOf= (id: string) => clients.find(client => client.id === id)?.name ?? 'Cliente removido'
  const open= new Set(requests.filter(r => r.status !== 'REJECTED').map(r => r.clientId))
  const available= clients.filter(client => !open.has(client.id))

  async function ask(event: FormEvent) {
    event.preventDefault()
    setSending(true)
    setError(null)
    try {
      const request= await api.post<ResidentRequest>('/api/user/resident-requests', { clientId })
      setLoad({ state: 'ready', clients, requests: [request, ...requests] })
      setClientId('')
    } catch (e) {
      setError(messageOf(e))
    } finally {
      setSending(false)
    }
  }

  return (
    <div className="form">
      <Identity account={account} />
      <section className="section" aria-labelledby="resident-title">
        <h3 id="resident-title">Residência</h3>
        {requests.length === 0
          ? <p className="muted">Não tem pedidos de residente.</p>
          : (
            <ul className="rows">
              {requests.map(request => (
                <li key={request.id}>
                  <span className="row-main"><span>{nameOf(request.clientId)}</span><span>{statusName[request.status]}</span></span>
                  <span className="muted">Pedido em {dayAndTime(request.requestedAt)}</span>
                </li>
              ))}
            </ul>
          )}
        {available.length > 0 && (
          <form className="form" onSubmit={ask}>
            <div className="field">
              <label htmlFor="resident-client">Pedir acesso de residente a</label>
              <select id="resident-client" required value={clientId} aria-describedby="resident-hint"
                      onChange={e => setClientId(e.target.value)}>
                <option value="">Escolha um cliente</option>
                {available.map(client => <option key={client.id} value={client.id}>{client.name}</option>)}
              </select>
              <small id="resident-hint">O cliente confirma o pedido. Os residentes podem ter outros veículos e tarifas.</small>
            </div>
            {error && <p className="form-error" role="alert">{error}</p>}
            <button className="button" type="submit" disabled={sending || !clientId}>Enviar pedido</button>
          </form>
        )}
      </section>
    </div>
  )
}

function Identity({ account }: { account: Account }) {
  return (
    <section className="section" aria-label="Conta">
      <p className="total-line">{account.name}</p>
      <p className="muted">{account.email}</p>
    </section>
  )
}
