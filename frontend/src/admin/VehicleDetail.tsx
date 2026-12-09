import { useState } from 'react'
import { Link, useParams } from 'react-router'
import { api } from '../api/client'
import type { AdminHub, ClientDetails, RegisteredVehicle, VehicleHistoryEntry, VehicleState } from '../api/types'
import { useAction } from '../api/useAction'
import { stateName } from '../manager/labels'
import { Battery } from '../user/Battery'
import { dayAndTime, vehicleName } from '../user/format'
import { causeName } from './labels'
import { Confirm, Done, Loading } from './parts'
import { useResource } from './useResource'

const MOVABLE: VehicleState[]= ['AVAILABLE', 'UNAVAILABLE', 'MAINTENANCE']

const afterChange: Record<VehicleState, string>= {
  AVAILABLE: 'está disponível.',
  RESERVED: 'está reservado.',
  IN_USE: 'está em viagem.',
  UNAVAILABLE: 'tem a bateria baixa e fica indisponível até carregar.',
  MAINTENANCE: 'está em manutenção.',
  RETIRED: 'saiu da frota.',
}

function Actions({ vehicle, hubs, clients, onChanged }: {
  vehicle: RegisteredVehicle
  hubs: AdminHub[]
  clients: ClientDetails[]
  onChanged: (vehicle: RegisteredVehicle, text: string) => void
}) {
  const [target, setTarget]= useState('')
  const { sending, error, run }= useAction()
  const destinations= hubs.filter(hub => hub.code !== vehicle.hubCode && hub.vehicles < hub.capacity)
  const chosen= destinations.find(hub => hub.code === target)
  const newOwner= chosen && chosen.clientId !== vehicle.clientId
    ? clients.find(client => client.id === chosen.clientId)?.name ?? 'outro cliente'
    : null

  function setState(state: VehicleState) {
    run(() => api.post<RegisteredVehicle>(`/api/admin/vehicles/${vehicle.code}/state`, { state }),
      changed => onChanged(changed, `${changed.code} ${afterChange[changed.state]}`))
  }

  if (vehicle.state === 'RETIRED') {
    return <p>Este veículo saiu da frota e já não muda de estado nem de hub.</p>
  }
  if (!MOVABLE.includes(vehicle.state)) {
    return <p>Um veículo reservado ou em viagem não muda de estado nem de hub à mão. Espere que a viagem acabe.</p>
  }

  return (
    <div className="stack">
      {error && <p className="form-error" role="alert">{error}</p>}
      <div className="actions">
        {vehicle.state === 'MAINTENANCE' ? (
          <button className="button primary" type="button" disabled={sending} onClick={() => setState('AVAILABLE')}>
            Tirar da manutenção
          </button>
        ) : (
          <button className="button" type="button" disabled={sending} onClick={() => setState('MAINTENANCE')}>
            Pôr em manutenção
          </button>
        )}
        <Confirm label="Retirar da frota" confirm={`Sim, retirar ${vehicle.code}`} disabled={sending}
                 warning="Um veículo retirado não volta à frota nem aceita leituras."
                 onConfirm={() => run(() => api.post<RegisteredVehicle>(`/api/admin/vehicles/${vehicle.code}/retire`),
                   changed => onChanged(changed, `${changed.code} saiu da frota.`))} />
      </div>
      <div className="form">
        <label className="field">
          Hub de destino
          <select value={target} onChange={e => setTarget(e.target.value)}>
            <option value="">Escolha um hub com lugar</option>
            {destinations.map(hub => (
              <option key={hub.code} value={hub.code}>{hub.code}, {hub.name}</option>
            ))}
          </select>
        </label>
        {newOwner && <p className="notice">{target} é de outro cliente: o veículo passa para {newOwner}.</p>}
        <div className="actions">
          <button className="button" type="button" disabled={sending || !chosen}
                  onClick={() => run(() => api.post<RegisteredVehicle>(`/api/admin/vehicles/${vehicle.code}/move`, { hubCode: target }),
                    changed => {
                      setTarget('')
                      onChanged(changed, `${changed.code} está agora em ${changed.hubCode}.`)
                    })}>
            Mudar de hub
          </button>
        </div>
      </div>
    </div>
  )
}

export function VehicleDetail() {
  const { code= '' }= useParams()
  const vehicle= useResource<RegisteredVehicle>(`/api/admin/vehicles/${code}`)
  const history= useResource<VehicleHistoryEntry[]>(`/api/admin/vehicles/${code}/history`)
  const hubs= useResource<AdminHub[]>('/api/admin/hubs')
  const clients= useResource<ClientDetails[]>('/api/admin/clients')
  const [done, setDone]= useState<string | null>(null)
  const clientList= clients.resource.state === 'ready' ? clients.resource.data : []

  function changed(_: RegisteredVehicle, text: string) {
    setDone(text)
    vehicle.reload()
    history.reload()
    hubs.reload()
  }

  return (
    <div className="stack">
      <Link className="back" to="/admin/frota">Toda a frota</Link>
      <Loading resource={vehicle.resource} what="o veículo" onRetry={vehicle.reload}>
        {vehicle.resource.state === 'ready' && (() => {
          const v= vehicle.resource.data
          const owner= clientList.find(client => client.id === v.clientId)
          return (
            <>
              <div className="report-head">
                <h2 className="num">{v.code}</h2>
                <p className="muted">{vehicleName[v.type]}, {v.model}</p>
              </div>
              <Done text={done} />
              <div className="detail-grid">
                <section className="panel stack" aria-labelledby="state-title">
                  <h3 id="state-title">{stateName[v.state]}</h3>
                  <dl className="facts">
                    <dt>Cliente</dt>
                    <dd>{owner ? <Link to={`/admin/clientes/${owner.id}`}>{owner.name}</Link> : v.clientId}</dd>
                    <dt>Hub</dt>
                    <dd className="num">{v.hubCode ?? 'Fora de um hub'}</dd>
                    <dt>Bateria</dt>
                    <dd><Battery percent={v.batteryPercent} /></dd>
                    <dt>Última leitura</dt>
                    <dd className="num">{v.lastReadingAt ? dayAndTime(v.lastReadingAt) : 'Ainda nenhuma'}</dd>
                  </dl>
                  <Loading resource={hubs.resource} what="os hubs" onRetry={hubs.reload}>
                    {hubs.resource.state === 'ready' && (
                      <Actions vehicle={v} hubs={hubs.resource.data} clients={clientList} onChanged={changed} />
                    )}
                  </Loading>
                </section>
                <section className="panel stack" aria-labelledby="history-title">
                  <h3 id="history-title">Histórico</h3>
                  <Loading resource={history.resource} what="o histórico" onRetry={history.reload}>
                    {history.resource.state === 'ready' && (history.resource.data.length === 0
                      ? <p>Sem mudanças de estado registadas.</p>
                      : (
                        <ul className="rows">
                          {history.resource.data.map(entry => (
                            <li key={entry.changedAt + entry.to}>
                              <div className="row-main">
                                <span>{stateName[entry.from]} para {stateName[entry.to].toLowerCase()}</span>
                                <span className="muted num">{dayAndTime(entry.changedAt)}</span>
                              </div>
                              <div className="row-line">
                                <span className="muted">{entry.changedBy ? `${causeName[entry.cause]}, por ${entry.changedBy}` : causeName[entry.cause]}</span>
                                <span className="muted num">{entry.hubCode ?? 'Fora de um hub'}</span>
                              </div>
                            </li>
                          ))}
                        </ul>
                      ))}
                  </Loading>
                </section>
              </div>
            </>
          )
        })()}
      </Loading>
    </div>
  )
}
