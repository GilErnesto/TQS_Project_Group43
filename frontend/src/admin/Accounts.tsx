import { useState, type FormEvent } from 'react'
import { api } from '../api/client'
import type { Account, ClientDetails, Role, RoleChange } from '../api/types'
import { useAction } from '../api/useAction'
import { dayAndTime } from '../user/format'
import { count, roleName, statusName } from './labels'
import { InviteLink } from './InviteLink'
import { Confirm, Done, Loading } from './parts'
import { useResource } from './useResource'

const FILTERS: [Role | '', string][]= [
  ['', 'Todas'],
  ['CLIENT_MANAGER', 'Gestores'],
  ['TECHNICIAN', 'Técnicos'],
  ['USER', 'Utilizadores'],
  ['ADMIN', 'Administradores'],
]
const ROLES= Object.keys(roleName) as Role[]

function NewAccount({ clients, onDone, onCancel }: {
  clients: ClientDetails[]
  onDone: (account: Account) => void
  onCancel: () => void
}) {
  const [name, setName]= useState('')
  const [email, setEmail]= useState('')
  const [role, setRole]= useState<'CLIENT_MANAGER' | 'TECHNICIAN'>('CLIENT_MANAGER')
  const [clientId, setClientId]= useState(clients[0]?.id ?? '')
  const [invalid, setInvalid]= useState<string | null>(null)
  const { sending, error, run }= useAction()

  function send(event: FormEvent) {
    event.preventDefault()
    if (!name.trim()) {
      setInvalid('Escreva o nome da pessoa.')
    } else if (!/^\S+@\S+\.\S+$/.test(email.trim())) {
      setInvalid('Escreva um email válido.')
    } else if (role === 'CLIENT_MANAGER' && !clientId) {
      setInvalid('Escolha o cliente do gestor.')
    } else {
      setInvalid(null)
      const body= role === 'CLIENT_MANAGER'
        ? { name: name.trim(), email: email.trim(), role, clientId }
        : { name: name.trim(), email: email.trim(), role }
      run(() => api.post<Account>('/api/admin/accounts', body), onDone)
    }
  }

  return (
    <form className="form panel" aria-label="Nova conta" onSubmit={send} noValidate>
      <h3>Nova conta</h3>
      <p className="hint">A pessoa recebe um email com uma ligação para escolher a palavra-passe. A ligação vale 24 horas.</p>
      <label className="field">
        Nome
        <input value={name} autoComplete="off" onChange={e => setName(e.target.value)} />
      </label>
      <label className="field">
        Email
        <input type="email" value={email} autoComplete="off" onChange={e => setEmail(e.target.value)} />
      </label>
      <fieldset className="choice">
        <legend>Papel</legend>
        <label>
          <input type="radio" name="new-role" checked={role === 'CLIENT_MANAGER'} onChange={() => setRole('CLIENT_MANAGER')} />
          Gestor de cliente
        </label>
        <label>
          <input type="radio" name="new-role" checked={role === 'TECHNICIAN'} onChange={() => setRole('TECHNICIAN')} />
          Técnico
        </label>
      </fieldset>
      {role === 'CLIENT_MANAGER' && (
        <label className="field">
          Cliente
          <select value={clientId} onChange={e => setClientId(e.target.value)}>
            {clients.map(client => <option key={client.id} value={client.id}>{client.name}</option>)}
          </select>
        </label>
      )}
      {(invalid ?? error) && <p className="form-error" role="alert">{invalid ?? error}</p>}
      <div className="actions">
        <button className="button primary" type="submit" disabled={sending}>Criar conta e enviar email</button>
        <button className="button quiet" type="button" onClick={onCancel}>Cancelar</button>
      </div>
    </form>
  )
}

function AccountRow({ account, me, clientName, onChanged }: {
  account: Account
  me: Account
  clientName: string | null
  onChanged: (text: string) => void
}) {
  const [role, setRole]= useState<Role>(account.role)
  const { sending, error, run }= useAction()
  const mine= account.id === me.id

  return (
    <li aria-label={account.name}>
      <div className="row-main">
        <span>{account.name}</span>
        <span className={account.status === 'ACTIVE' ? undefined : 'muted'}>{statusName[account.status]}</span>
      </div>
      <div className="row-line">
        <span className="muted">{account.email}</span>
        <span className="muted">{roleName[account.role]}{clientName && `, ${clientName}`}</span>
      </div>
      {mine ? <p className="muted">A sua conta</p> : (
        <div className="row-actions">
          <select value={role} aria-label={`Papel de ${account.name}`} onChange={e => setRole(e.target.value as Role)}>
            {ROLES.map(option => <option key={option} value={option}>{roleName[option]}</option>)}
          </select>
          <button className="button" type="button" disabled={sending || role === account.role}
                  onClick={() => run(() => api.put<Account>(`/api/admin/accounts/${account.id}/role`, { role }),
                    changed => onChanged(`${changed.name} passou a ${roleName[changed.role]}.`))}>
            Mudar papel
          </button>
          {account.status !== 'DEACTIVATED' && (
            <Confirm label="Desativar" confirm={`Sim, desativar ${account.name}`} disabled={sending}
                     warning="A pessoa deixa de conseguir entrar e as sessões abertas terminam já."
                     onConfirm={() => run(() => api.post<Account>(`/api/admin/accounts/${account.id}/deactivate`),
                       changed => onChanged(`A conta de ${changed.name} foi desativada e as sessões abertas terminaram.`))} />
          )}
        </div>
      )}
      {error && <p className="form-error" role="alert">{error}</p>}
    </li>
  )
}

export function Accounts({ me }: { me: Account }) {
  const [filter, setFilter]= useState<Role | ''>('')
  const [adding, setAdding]= useState(false)
  const [done, setDone]= useState<string | null>(null)
  const [invite, setInvite]= useState<string | null>(null)
  const accounts= useResource<Account[]>(filter ? `/api/admin/accounts?role=${filter}` : '/api/admin/accounts')
  const clients= useResource<ClientDetails[]>('/api/admin/clients')
  const changes= useResource<RoleChange[]>('/api/admin/role-changes')
  const clientList= clients.resource.state === 'ready' ? clients.resource.data : []
  const list= accounts.resource.state === 'ready' ? accounts.resource.data : []
  const nameOf= (id: string) => list.find(account => account.id === id)?.name ?? 'Conta'

  function changed(text: string) {
    setDone(text)
    accounts.reload()
    changes.reload()
  }

  return (
    <div className="stack">
      <div className="page-bar">
        <h2>Contas</h2>
        {!adding && <button className="button primary" type="button" onClick={() => { setDone(null); setInvite(null); setAdding(true) }}>Criar conta</button>}
      </div>
      {adding && (
        <NewAccount clients={clientList} onCancel={() => setAdding(false)}
                    onDone={account => {
                      setAdding(false)
                      setInvite(account.email)
                      changed(`Conta criada. ${account.name} recebe um email para definir a palavra-passe.`)
                    }} />
      )}
      <Done text={done} />
      {invite && <InviteLink email={invite} />}
      <fieldset className="choice">
        <legend>Mostrar</legend>
        {FILTERS.map(([value, label]) => (
          <label key={label}>
            <input type="radio" name="account-filter" checked={filter === value} onChange={() => setFilter(value)} />
            {label}
          </label>
        ))}
      </fieldset>
      <Loading resource={accounts.resource} what="as contas" onRetry={accounts.reload}>
        <p className="muted num" aria-live="polite">{count(list.length, 'conta', 'contas')}</p>
        {list.length === 0 ? <p className="panel">Não há contas com este papel.</p> : (
          <ul className="rows panel">
            {list.map(account => (
              <AccountRow key={`${account.id}-${account.role}-${account.status}`} account={account} me={me} onChanged={changed}
                          clientName={account.clientId ? clientList.find(client => client.id === account.clientId)?.name ?? null : null} />
            ))}
          </ul>
        )}
      </Loading>
      <details className="panel days">
        <summary>Mudanças de papel</summary>
        <Loading resource={changes.resource} what="as mudanças de papel" onRetry={changes.reload}>
          {changes.resource.state === 'ready' && (changes.resource.data.length === 0 ? <p>Ainda ninguém mudou de papel.</p> : (
            <ul className="rows">
              {changes.resource.data.map(change => (
                <li key={change.accountId + change.at}>
                  <div className="row-main">
                    <span>{nameOf(change.accountId)}: {roleName[change.from]} para {roleName[change.to]}</span>
                    <span className="muted num">{dayAndTime(change.at)}</span>
                  </div>
                  <span className="muted">Por {change.author}</span>
                </li>
              ))}
            </ul>
          ))}
        </Loading>
      </details>
    </div>
  )
}
