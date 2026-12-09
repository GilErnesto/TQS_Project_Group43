import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { api } from '../api/client'
import type { AdminHub, ClientDetails, ClientTerms } from '../api/types'
import { ClientForm } from './ClientForm'
import { clientTypeName, count, percent } from './labels'
import { Loading } from './parts'
import { useResource } from './useResource'

function ClientBox({ client, hubs }: { client: ClientDetails; hubs: AdminHub[] }) {
  const own= hubs.filter(hub => hub.clientId === client.id)
  const vehicles= own.reduce((sum, hub) => sum + hub.vehicles, 0)
  return (
    <Link className="client-box" to={`/admin/clientes/${client.id}`}>
      <span className="client-name">{client.name}</span>
      <span className="muted">{clientTypeName[client.type]}</span>
      <span className="num">{count(own.length, 'hub', 'hubs')}, {count(vehicles, 'veículo', 'veículos')} nos hubs</span>
      <dl className="terms">
        <div><dt>Disponibilidade</dt><dd className="num">{percent(client.slaAvailabilityTargetPct)}</dd></div>
        <div><dt>Tickets no prazo</dt><dd className="num">{percent(client.slaTicketTargetPct)}</dd></div>
        <div><dt>Comissão</dt><dd className="num">{percent(client.commissionPct)}</dd></div>
      </dl>
    </Link>
  )
}

export function Clients() {
  const navigate= useNavigate()
  const clients= useResource<ClientDetails[]>('/api/admin/clients')
  const hubs= useResource<AdminHub[]>('/api/admin/hubs')
  const [adding, setAdding]= useState(false)

  async function create(terms: ClientTerms) {
    const created= await api.post<ClientDetails>('/api/admin/clients', terms)
    navigate(`/admin/clientes/${created.id}`)
  }

  const list= clients.resource.state === 'ready' ? clients.resource.data : []
  const allHubs= hubs.resource.state === 'ready' ? hubs.resource.data : []

  return (
    <div className="stack">
      <div className="page-bar">
        <h2>Clientes</h2>
        {!adding && <button className="button primary" type="button" onClick={() => setAdding(true)}>Adicionar cliente</button>}
      </div>
      {adding && <ClientForm title="Novo cliente" submit="Criar cliente" onSave={create} onCancel={() => setAdding(false)} />}
      <Loading resource={clients.resource} what="os clientes" onRetry={clients.reload}>
        {list.length === 0 ? (
          <p className="panel">Ainda não há clientes. Adicione o primeiro para lhe dar hubs e veículos.</p>
        ) : (
          <ul className="client-boxes">
            {list.map(client => <li key={client.id}><ClientBox client={client} hubs={allHubs} /></li>)}
          </ul>
        )}
      </Loading>
    </div>
  )
}
