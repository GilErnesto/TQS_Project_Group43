import { useCallback, useEffect, useState } from 'react'
import { api, messageOf } from '../api/client'
import { usePolling } from '../api/usePolling'
import { DotLegend } from '../map/DotLegend'
import { withPosition } from '../map/withPosition'
import type { ClientHub, ClientVehicle, VehicleState } from '../api/types'
import { Battery } from '../user/Battery'
import { vehicleName } from '../user/format'
import { FleetMap } from './FleetMap'
import { stateCount, stateName } from './labels'

type Load= { state: 'loading' } | { state: 'error'; message: string } | { state: 'ready'; hubs: ClientHub[]; vehicles: ClientVehicle[] }

const ORDER: VehicleState[]= ['AVAILABLE', 'RESERVED', 'IN_USE', 'UNAVAILABLE', 'MAINTENANCE', 'RETIRED']

function VehicleList({ vehicles }: { vehicles: ClientVehicle[] }) {
  return (
    <ul className="vehicles">
      {vehicles.map(vehicle => (
        <li key={vehicle.id} className="vehicle">
          <div className="vehicle-line">
            <strong className="num">{vehicle.id}</strong>
            <span>{stateName[vehicle.state]}</span>
          </div>
          <div className="vehicle-line">
            <span className="muted">{vehicleName[vehicle.type]}</span>
            <Battery percent={vehicle.batteryPercent} />
          </div>
        </li>
      ))}
    </ul>
  )
}

export function Fleet() {
  const [load, setLoad]= useState<Load>({ state: 'loading' })
  const [selected, setSelected]= useState<string | null>(null)

  const fetchAll= useCallback(() => {
    Promise.all([api.get<ClientHub[]>('/api/client/hubs'), api.get<ClientVehicle[]>('/api/client/vehicles')])
      .then(([hubs, vehicles]) => setLoad({ state: 'ready', hubs, vehicles }))
      .catch(e => setLoad(current => current.state === 'ready' ? current : { state: 'error', message: messageOf(e) }))
  }, [])

  useEffect(fetchAll, [fetchAll])
  usePolling(fetchAll)

  function retry() {
    setLoad({ state: 'loading' })
    fetchAll()
  }

  const hubs= load.state === 'ready' ? load.hubs : []
  const vehicles= load.state === 'ready' ? load.vehicles : []
  const counts= ORDER.map(state => [state, vehicles.filter(vehicle => vehicle.state === state).length] as const)
    .filter(([, count]) => count > 0)
  const outside= vehicles.filter(vehicle => !vehicle.hubCode && vehicle.state !== 'RETIRED')
  const hub= hubs.find(candidate => candidate.code === selected)

  return (
    <div className="fleet">
      <FleetMap hubs={hubs} selected={selected} onSelect={setSelected}
                outside={withPosition(outside).map(vehicle => ({ code: vehicle.id, state: vehicle.state, position: vehicle.position }))} />
      <div className="fleet-panel">
        {load.state === 'loading' && <p className="muted" role="status">A carregar a frota…</p>}
        {load.state === 'error' && (
          <div className="form">
            <p className="form-error" role="alert">{load.message}</p>
            <div className="actions"><button className="button" type="button" onClick={retry}>Tentar outra vez</button></div>
          </div>
        )}
        {load.state === 'ready' && (
          <>
            {vehicles.length === 0
              ? <p>A organização ainda não tem veículos registados.</p>
              : (
                <ul className="state-counts" aria-label="Veículos por estado">
                  {counts.map(([state, count]) => (
                    <li key={state}>{`${count} ${stateCount[state][count === 1 ? 0 : 1]}`}</li>
                  ))}
                </ul>
              )}
            {outside.length > 0 && <DotLegend still="Parado fora de um hub" />}
            {hub ? (
              <section aria-label={`${hub.name} (${hub.code})`} className="section">
                <div className="sheet-head">
                  <div>
                    <h2>{hub.name}</h2>
                    <p className="muted"><span className="num">{hub.code}</span>, <span>{`${hub.vehicles} de ${hub.capacity} lugares ocupados`}</span></p>
                  </div>
                  <button className="button quiet" type="button" onClick={() => setSelected(null)}>Todos os hubs</button>
                </div>
                {vehicles.some(vehicle => vehicle.hubCode === hub.code)
                  ? <VehicleList vehicles={vehicles.filter(vehicle => vehicle.hubCode === hub.code)} />
                  : <p className="muted">Este hub não tem veículos agora.</p>}
              </section>
            ) : (
              <section aria-labelledby="hubs-title" className="section">
                <h2 id="hubs-title">Hubs</h2>
                {hubs.length === 0 ? <p className="muted">A organização ainda não tem hubs.</p> : (
                  <ul className="hub-list">
                    {hubs.map(candidate => (
                      <li key={candidate.code}>
                        <button type="button" className="hub-row" onClick={() => setSelected(candidate.code)}>
                          <span><strong>{candidate.name}</strong> <span className="num muted">{candidate.code}</span></span>
                          <span className="num">{`${candidate.vehicles} de ${candidate.capacity}`}</span>
                        </button>
                      </li>
                    ))}
                  </ul>
                )}
              </section>
            )}
            {outside.length > 0 && (
              <section aria-label="Fora de um hub" className="section">
                <h2>Fora de um hub</h2>
                <VehicleList vehicles={outside} />
              </section>
            )}
          </>
        )}
      </div>
    </div>
  )
}
