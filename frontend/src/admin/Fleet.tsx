import { useState } from 'react'
import { Link } from 'react-router'
import type { ClientDetails, FleetVehicle, VehicleState, VehicleType } from '../api/types'
import { usePolling } from '../api/usePolling'
import { stateName } from '../manager/labels'
import { DotLegend } from '../map/DotLegend'
import { withPosition } from '../map/withPosition'
import { Battery } from '../user/Battery'
import { vehicleName } from '../user/format'
import { count } from './labels'
import { LiveFleetMap } from './LiveFleetMap'
import { Loading } from './parts'
import { useResource } from './useResource'

const STATES= Object.keys(stateName) as VehicleState[]
const TYPES= Object.keys(vehicleName) as VehicleType[]

function toggled<T>(list: T[], value: T): T[] {
  return list.includes(value) ? list.filter(item => item !== value) : [...list, value]
}

export function Fleet() {
  const [states, setStates]= useState<VehicleState[]>([])
  const [types, setTypes]= useState<VehicleType[]>([])
  const [clientId, setClientId]= useState('')
  const clients= useResource<ClientDetails[]>('/api/admin/clients')

  const query= new URLSearchParams()
  states.forEach(state => query.append('state', state))
  types.forEach(type => query.append('type', type))
  if (clientId) {
    query.append('clientId', clientId)
  }
  const path= query.size > 0 ? `/api/admin/vehicles?${query}` : '/api/admin/vehicles'
  const { resource, reload }= useResource<FleetVehicle[]>(path)
  const vehicles= resource.state === 'ready' ? resource.data : []
  const placed= withPosition(vehicles)
  usePolling(reload)

  return (
    <div className="stack">
      <h2>Frota</h2>
      <div className="filters panel">
        <fieldset className="choice">
          <legend>Estado</legend>
          {STATES.map(state => (
            <label key={state}>
              <input type="checkbox" checked={states.includes(state)} onChange={() => setStates(toggled(states, state))} />
              {stateName[state]}
            </label>
          ))}
        </fieldset>
        <fieldset className="choice">
          <legend>Tipo</legend>
          {TYPES.map(type => (
            <label key={type}>
              <input type="checkbox" checked={types.includes(type)} onChange={() => setTypes(toggled(types, type))} />
              {vehicleName[type]}
            </label>
          ))}
        </fieldset>
        <label className="field">
          Cliente
          <select value={clientId} onChange={e => setClientId(e.target.value)}>
            <option value="">Todos os clientes</option>
            {clients.resource.state === 'ready' && clients.resource.data.map(client => (
              <option key={client.id} value={client.id}>{client.name}</option>
            ))}
          </select>
        </label>
      </div>
      <Loading resource={resource} what="a frota" onRetry={reload}>
        <p className="muted num" aria-live="polite">{count(vehicles.length, 'veículo', 'veículos')}</p>
        {placed.length > 0 && (
          <div className="live-fleet">
            <LiveFleetMap vehicles={placed} />
            <DotLegend still="Parado (toque num ponto para abrir o veículo)" />
          </div>
        )}
        {vehicles.length === 0 ? (
          <p className="panel">Nenhum veículo com estes filtros. Tire um filtro ou registe veículos na página de um cliente.</p>
        ) : (
          <ul className="link-rows panel">
            {vehicles.map(vehicle => (
              <li key={vehicle.code}>
                <Link to={`/admin/frota/${vehicle.code}`}>
                  <span className="row-main">
                    <span className="num">{vehicle.code}</span>
                    <span>{stateName[vehicle.state]}</span>
                  </span>
                  <span className="row-line">
                    <span className="muted">{vehicleName[vehicle.type]}, {vehicle.model}</span>
                    {vehicle.state !== 'RETIRED' && <Battery percent={vehicle.batteryPercent} />}
                  </span>
                  <span className="row-line">
                    <span className="muted">{vehicle.clientName}, {vehicle.hubCode ?? 'fora de um hub'}</span>
                    {vehicle.telemetryOverdue && <span className="below">Sem leitura recente</span>}
                  </span>
                </Link>
              </li>
            ))}
          </ul>
        )}
      </Loading>
    </div>
  )
}
