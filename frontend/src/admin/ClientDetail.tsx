import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { api, messageOf } from '../api/client'
import type { AdminHub, ClientChange, ClientDetails, ClientTerms, FleetVehicle, HubChange, HubTerms } from '../api/types'
import { stateName } from '../manager/labels'
import { dayAndTime, vehicleName } from '../user/format'
import { ClientForm } from './ClientForm'
import { HubForm } from './HubForm'
import { actionName, clientTypeName, percent } from './labels'
import { Confirm, Done, Loading } from './parts'
import { useResource } from './useResource'
import { VehicleForm } from './VehicleForm'

const TERM_NAMES: [keyof ClientTerms, string][]= [
  ['name', 'Nome'],
  ['type', 'Tipo'],
  ['slaAvailabilityTargetPct', 'Meta de disponibilidade'],
  ['slaTicketTargetPct', 'Meta de tickets no prazo'],
  ['commissionPct', 'Comissão'],
]

function termText(terms: ClientTerms, key: keyof ClientTerms): string {
  const value= terms[key]
  if (key === 'type') {
    return clientTypeName[terms.type]
  }
  return typeof value === 'number' ? percent(value) : String(value)
}

function differences(change: ClientChange): string[] {
  const { before, after }= change
  if (!before || !after) {
    return []
  }
  return TERM_NAMES.filter(([key]) => before[key] !== after[key])
    .map(([key, label]) => `${label}: ${termText(before, key)} para ${termText(after, key)}`)
}

function hubDifferences(change: HubChange): string[] {
  const { before, after }= change
  if (!before || !after) {
    return []
  }
  const lines: string[]= []
  if (before.name !== after.name) {
    lines.push(`Nome: ${before.name} para ${after.name}`)
  }
  if (before.capacity !== after.capacity) {
    lines.push(`Lugares: ${before.capacity} para ${after.capacity}`)
  }
  if (before.location.lat !== after.location.lat || before.location.lon !== after.location.lon) {
    lines.push('Mudou de sítio no mapa')
  }
  return lines
}

function HubHistory({ code }: { code: string }) {
  const { resource, reload }= useResource<HubChange[]>(`/api/admin/hub-changes?hubCode=${encodeURIComponent(code)}`)
  return (
    <Loading resource={resource} what="o histórico" onRetry={reload}>
      {resource.state === 'ready' && (
        <ul className="plain">
          {resource.data.map(change => (
            <li key={change.changedAt + change.action}>
              <span>{actionName[change.action]}</span>, <span className="num">{dayAndTime(change.changedAt)}</span>, por {change.changedBy}
              {hubDifferences(change).map(line => <span key={line} className="change-line">{line}</span>)}
            </li>
          ))}
        </ul>
      )}
    </Loading>
  )
}

function HubRowHistory({ code }: { code: string }) {
  const [open, setOpen]= useState(false)
  return (
    <details onToggle={event => setOpen(event.currentTarget.open)}>
      <summary>Histórico de {code}</summary>
      {open && <HubHistory code={code} />}
    </details>
  )
}

function Hubs({ clientId }: { clientId: string }) {
  const { resource, reload }= useResource<AdminHub[]>(`/api/admin/hubs?clientId=${clientId}`)
  const [editing, setEditing]= useState<AdminHub | 'new' | null>(null)
  const [done, setDone]= useState<string | null>(null)
  const [error, setError]= useState<string | null>(null)
  const hubs= resource.state === 'ready' ? resource.data : []

  async function save(code: string, terms: HubTerms) {
    if (editing === 'new') {
      await api.post('/api/admin/hubs', { code, clientId, ...terms })
      setDone(`Hub ${code} criado.`)
    } else if (editing) {
      await api.put(`/api/admin/hubs/${editing.code}`, terms)
      setDone(`Hub ${editing.code} guardado.`)
    }
    setEditing(null)
    reload()
  }

  async function remove(hub: AdminHub) {
    setError(null)
    setDone(null)
    try {
      await api.del(`/api/admin/hubs/${hub.code}`)
      setDone(`Hub ${hub.code} removido.`)
      reload()
    } catch (e) {
      setError(messageOf(e))
    }
  }

  return (
    <section className="panel stack" aria-labelledby="hubs-title">
      <div className="page-bar">
        <h3 id="hubs-title">Hubs</h3>
        {editing === null && <button className="button" type="button" onClick={() => { setDone(null); setEditing('new') }}>Adicionar hub</button>}
      </div>
      <Done text={done} />
      {error && <p className="form-error" role="alert">{error}</p>}
      {editing !== null && (
        <HubForm key={editing === 'new' ? 'new' : editing.code} hub={editing === 'new' ? undefined : editing}
                 around={hubs[0]?.location} onSave={save} onCancel={() => setEditing(null)} />
      )}
      <Loading resource={resource} what="os hubs" onRetry={reload}>
        {hubs.length === 0 ? <p>Este cliente ainda não tem hubs. Sem hub, não se registam veículos.</p> : (
          <ul className="rows">
            {hubs.map(hub => (
              <li key={hub.code}>
                <div className="row-main">
                  <span><span className="num">{hub.code}</span> <span>{hub.name}</span></span>
                  {hub.vehicles >= hub.capacity && <span className="below">Cheio</span>}
                </div>
                <span className="muted num">{hub.vehicles} de {hub.capacity} lugares</span>
                <div className="actions">
                  <button className="button" type="button" onClick={() => { setDone(null); setEditing(hub) }}>Editar</button>
                  <Confirm label="Remover" confirm={`Sim, remover ${hub.code}`}
                           warning="Um hub só sai quando não tem veículos nem reservas ativas. O histórico fica."
                           onConfirm={() => remove(hub)} />
                </div>
                <HubRowHistory code={hub.code} />
              </li>
            ))}
          </ul>
        )}
      </Loading>
    </section>
  )
}

function Vehicles({ clientId }: { clientId: string }) {
  const vehicles= useResource<FleetVehicle[]>(`/api/admin/vehicles?clientId=${clientId}`)
  const hubs= useResource<AdminHub[]>(`/api/admin/hubs?clientId=${clientId}`)
  const [adding, setAdding]= useState(false)
  const [done, setDone]= useState<string | null>(null)
  const list= vehicles.resource.state === 'ready' ? vehicles.resource.data : []

  return (
    <section className="panel stack" aria-labelledby="vehicles-title">
      <div className="page-bar">
        <h3 id="vehicles-title">Veículos</h3>
        {!adding && <button className="button" type="button" onClick={() => { setDone(null); hubs.reload(); setAdding(true) }}>Registar veículo</button>}
      </div>
      <Done text={done} />
      {adding && hubs.resource.state === 'ready' && (
        <VehicleForm clientId={clientId} hubs={hubs.resource.data} onCancel={() => setAdding(false)}
                     onDone={vehicle => {
                       setAdding(false)
                       setDone(`${vehicle.code} registado. Fica disponível quando enviar a primeira leitura com bateria.`)
                       vehicles.reload()
                       hubs.reload()
                     }} />
      )}
      <Loading resource={vehicles.resource} what="os veículos" onRetry={vehicles.reload}>
        {list.length === 0 ? <p>Este cliente ainda não tem veículos.</p> : (
          <ul className="link-rows">
            {list.map(vehicle => (
              <li key={vehicle.code}>
                <Link to={`/admin/frota/${vehicle.code}`}>
                  <span className="num">{vehicle.code}</span>
                  <span className="muted">{vehicleName[vehicle.type]}, {vehicle.hubCode ?? 'fora de um hub'}</span>
                  <span>{stateName[vehicle.state]}</span>
                </Link>
              </li>
            ))}
          </ul>
        )}
      </Loading>
    </section>
  )
}

function History({ clientId }: { clientId: string }) {
  const { resource, reload }= useResource<ClientChange[]>(`/api/admin/client-changes?clientId=${clientId}`)
  return (
    <details className="panel days">
      <summary>Histórico de alterações</summary>
      <Loading resource={resource} what="o histórico" onRetry={reload}>
        {resource.state === 'ready' && (
          <ul className="rows">
            {resource.data.map(change => (
              <li key={change.changedAt + change.action}>
                <div className="row-main">
                  <span>{actionName[change.action]}</span>
                  <span className="muted num">{dayAndTime(change.changedAt)}</span>
                </div>
                <span className="muted">Por {change.changedBy}</span>
                {differences(change).map(line => <span key={line}>{line}</span>)}
              </li>
            ))}
          </ul>
        )}
      </Loading>
    </details>
  )
}

export function ClientDetail() {
  const { id= '' }= useParams()
  const navigate= useNavigate()
  const { resource, reload }= useResource<ClientDetails>(`/api/admin/clients/${id}`)
  const [editing, setEditing]= useState(false)
  const [done, setDone]= useState<string | null>(null)
  const [error, setError]= useState<string | null>(null)

  async function save(terms: ClientTerms) {
    await api.put(`/api/admin/clients/${id}`, terms)
    setEditing(false)
    setDone('Termos guardados.')
    reload()
  }

  async function remove() {
    setError(null)
    try {
      await api.del(`/api/admin/clients/${id}`)
      navigate('/admin', { replace: true })
    } catch (e) {
      setError(messageOf(e))
    }
  }

  return (
    <div className="stack">
      <Link className="back" to="/admin">Todos os clientes</Link>
      <Loading resource={resource} what="o cliente" onRetry={reload}>
        {resource.state === 'ready' && (
          <>
            <div className="report-head">
              <h2>{resource.data.name}</h2>
              <p className="muted">{clientTypeName[resource.data.type]}</p>
            </div>
            <Done text={done} />
            {editing ? (
              <ClientForm title="Termos do cliente" initial={resource.data} submit="Guardar termos" onSave={save}
                          onCancel={() => setEditing(false)} />
            ) : (
              <section className="panel stack" aria-labelledby="terms-title">
                <div className="page-bar">
                  <h3 id="terms-title">Termos</h3>
                  <button className="button" type="button" onClick={() => { setDone(null); setEditing(true) }}>Editar termos</button>
                </div>
                <dl className="terms wide">
                  <div><dt>Meta de disponibilidade</dt><dd className="num">{percent(resource.data.slaAvailabilityTargetPct)}</dd></div>
                  <div><dt>Meta de tickets no prazo</dt><dd className="num">{percent(resource.data.slaTicketTargetPct)}</dd></div>
                  <div><dt>Comissão</dt><dd className="num">{percent(resource.data.commissionPct)}</dd></div>
                </dl>
              </section>
            )}
            <div className="detail-grid">
              <Hubs clientId={id} />
              <Vehicles clientId={id} />
            </div>
            <History clientId={id} />
            <section className="stack" aria-label="Remover cliente">
              {error && <p className="form-error" role="alert">{error}</p>}
              <Confirm label="Remover cliente" confirm={`Sim, remover ${resource.data.name}`}
                       warning={`Os gestores de ${resource.data.name} ficam sem acesso. Só funciona sem hubs, veículos nem reservas ativas.`}
                       onConfirm={remove} />
            </section>
          </>
        )}
      </Loading>
    </div>
  )
}
