import { useEffect, useState } from 'react'
import { api, messageOf } from '../api/client'
import type { AvailableVehicle, SuggestedRoute } from '../api/types'
import type { Point } from '../map/motion'
import { sameRoute, type ChosenRoute, type RouteKind } from './chosenRoute'
import { distanceText, vehicleName } from './format'

type Outcome= { key: string; routes: SuggestedRoute[] } | { key: string; error: string }

interface Props {
  vehicle: AvailableVehicle
  hubCode: string
  destination: Point | null
  picking: boolean
  chosen: ChosenRoute | null
  onChoose: (route: SuggestedRoute, kind: RouteKind) => void
  onClear: () => void
  onPicking: (picking: boolean) => void
  onBack: () => void
}

const EMPTY= {
  scenic: 'Não há percursos panorâmicos ao alcance da bateria deste veículo.',
  fastest: 'Não há percurso até ao hub mais perto deste destino. Já pode estar nele, ou a bateria não chega.',
}

function listed(names: string[]): string {
  return names.length < 2 ? names.join('') : `${names.slice(0, -1).join(', ')} e ${names[names.length - 1]}`
}

function around(degrees: number): number {
  return Number(degrees.toFixed(5))
}

function urlOf(kind: RouteKind, code: string, destination: Point | null): string | null {
  const vehicle= `vehicleCode=${encodeURIComponent(code)}`
  if (kind === 'scenic') {
    return `/api/user/routes/scenic?${vehicle}`
  }
  return destination ? `/api/user/routes/fastest?${vehicle}&lat=${around(destination.lat)}&lon=${around(destination.lon)}` : null
}

export function RoutesPanel({ vehicle, hubCode, destination, picking, chosen, onChoose, onClear, onPicking,
                              onBack }: Props) {
  const [kind, setKind]= useState<RouteKind>(chosen?.kind ?? 'scenic')
  const [attempt, setAttempt]= useState(0)
  const [outcome, setOutcome]= useState<Outcome | null>(null)

  const url= urlOf(kind, vehicle.code, destination)
  const key= `${attempt} ${url}`
  const current= outcome?.key === key ? outcome : null
  const routes= current && 'routes' in current ? current.routes : null

  useEffect(() => {
    if (url === null) {
      return
    }
    let stale= false
    const settle= (next: Outcome) => {
      if (!stale) {
        setOutcome(next)
      }
    }
    api.get<SuggestedRoute[]>(url)
      .then(found => settle({ key, routes: found }))
      .catch(e => settle({ key, error: messageOf(e) }))
    return () => {
      stale= true
    }
  }, [url, key])

  function retry() {
    setAttempt(count => count + 1)
  }

  function changeKind(next: RouteKind) {
    setKind(next)
    onPicking(false)
  }

  return (
    <section className="hub-panel routes-panel" aria-labelledby="routes-title">
      <div className="sheet-head">
        <div>
          <h2 id="routes-title">Percursos</h2>
          <p className="muted num">
            {vehicleName[vehicle.type]} <span className="route-code">{vehicle.code}</span>{`, bateria ${vehicle.batteryPercent} %`}
          </p>
        </div>
        <button className="button quiet" type="button" onClick={onBack}>Voltar aos veículos</button>
      </div>
      <fieldset className="choice">
        <legend>Tipo de percurso</legend>
        <label>
          <input type="radio" name="route-kind" checked={kind === 'scenic'} onChange={() => changeKind('scenic')} />
          Panorâmicos
        </label>
        <label>
          <input type="radio" name="route-kind" checked={kind === 'fastest'} onChange={() => changeKind('fastest')} />
          Mais rápidos
        </label>
      </fieldset>
      {kind === 'fastest' && (
        <Destination destination={destination} picking={picking} onPicking={onPicking} />
      )}
      {url !== null && !picking && current === null && <p className="muted" role="status">A procurar percursos…</p>}
      {current && 'error' in current && (
        <div className="section">
          <p className="form-error" role="alert">{current.error}</p>
          <div className="actions"><button className="button" type="button" onClick={retry}>Tentar outra vez</button></div>
        </div>
      )}
      {routes && routes.length === 0 && !picking && <p>{EMPTY[kind]}</p>}
      {routes && routes.length > 0 && !picking && (
        <>
          <p className="muted">
            {chosen
              ? 'O percurso escolhido fica no mapa até o limpar.'
              : 'Toque num percurso para o escolher e ver no mapa.'}
          </p>
          <ul className="routes">
            {routes.map((route, index) => {
              const selected= chosen !== null && sameRoute(chosen.route, route)
              return (
                <li key={`${route.endHubCode}-${index}`}>
                  <RouteChoice route={route} hubCode={hubCode} selected={selected}
                               onChoose={() => onChoose(route, kind)} />
                </li>
              )
            })}
          </ul>
        </>
      )}
      {chosen && !picking && (
        <div className="actions">
          <button className="button primary" type="button" onClick={onBack}>Continuar com este percurso</button>
          <button className="button quiet" type="button" onClick={onClear}>Limpar percurso</button>
        </div>
      )}
    </section>
  )
}

interface DestinationProps {
  destination: Point | null
  picking: boolean
  onPicking: (picking: boolean) => void
}

function Destination({ destination, picking, onPicking }: DestinationProps) {
  if (picking) {
    return (
      <div className="section">
        <p role="status">Toque no mapa onde quer chegar.</p>
        <div className="actions"><button className="button" type="button" onClick={() => onPicking(false)}>Cancelar</button></div>
      </div>
    )
  }
  if (destination === null) {
    return (
      <div className="section">
        <p>Marque no mapa para onde quer ir. Mostramos os percursos até ao hub mais perto.</p>
        <div className="actions">
          <button className="button primary" type="button" onClick={() => onPicking(true)}>Marcar destino no mapa</button>
        </div>
      </div>
    )
  }
  return (
    <div className="actions destination-line">
      <span>Destino marcado no mapa.</span>
      <button className="button" type="button" onClick={() => onPicking(true)}>Mudar destino</button>
    </div>
  )
}

interface ChoiceProps {
  route: SuggestedRoute
  hubCode: string
  selected: boolean
  onChoose: () => void
}

function RouteChoice({ route, hubCode, selected, onChoose }: ChoiceProps) {
  const names= route.pointsOfInterest.map(point => point.name)
  return (
    <button className="route-choice" type="button" aria-pressed={selected} onClick={onChoose}>
      <span className="route-title">
        <strong>{route.endHubCode === hubCode ? 'Volta a este hub' : `Até ${route.endHubName}`}</strong>
        {selected && <span className="route-on">Escolhido</span>}
      </span>
      <span className="route-stats">
        <span><span className="muted">Distância</span> <b className="num">{distanceText(route.distanceMetres)}</b></span>
        <span><span className="muted">Subida</span> <b className="num">{`${route.climbMetres} m`}</b></span>
        <span><span className="muted">Duração</span> <b className="num">{`${route.estimatedMinutes} min`}</b></span>
        <span><span className="muted">Bateria</span> <b className="num">{`${route.estimatedBatteryPercent} %`}</b></span>
      </span>
      {names.length > 0 && <span className="muted">{`Passa por ${listed(names)}.`}</span>}
    </button>
  )
}
