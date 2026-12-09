import { useCallback, useEffect, useId, useState, type FormEvent } from 'react'
import { api, messageOf } from '../api/client'
import type { AvailableVehicle, Booking, HubAvailability, HubOnMap, Trip } from '../api/types'
import { Battery } from './Battery'
import { distanceText, plural, vehicleName, vehicleNamePlural } from './format'

interface Props {
  hub: HubOnMap
  busy: boolean
  onBooked: (booking: Booking) => void
  onStarted: (trip: Trip) => void
  onClose: () => void
  onChoose: (code: string) => void
}

type Load= { state: 'loading' } | { state: 'error'; message: string } | { state: 'ready'; vehicles: AvailableVehicle[] }

const MAX_ADVANCE_MS= 24 * 60 * 60 * 1000

export function HubSheet({ hub, busy, onBooked, onStarted, onClose, onChoose }: Props) {
  const [load, setLoad]= useState<Load>({ state: 'loading' })

  const fetchVehicles= useCallback(() => {
    api.get<HubAvailability[]>(`/api/user/vehicles/search?hubCode=${encodeURIComponent(hub.code)}`)
      .then(results => {
        const vehicles= results.find(result => result.hubCode === hub.code)?.vehicles ?? []
        setLoad({ state: 'ready', vehicles: [...vehicles].sort((a, b) => b.batteryPercent - a.batteryPercent) })
      })
      .catch(e => setLoad({ state: 'error', message: messageOf(e) }))
  }, [hub.code])

  useEffect(fetchVehicles, [fetchVehicles])

  function retry() {
    setLoad({ state: 'loading' })
    fetchVehicles()
  }

  return (
    <section className="hub-panel" aria-labelledby="hub-title">
      <div className="sheet-head">
        <div>
          <h2 id="hub-title">{hub.name}</h2>
          <p className="counts">
            <span><strong className="num">{hub.available.E_BIKE}</strong> {vehicleNamePlural.E_BIKE}</span>
            <span><strong className="num">{hub.available.E_SCOOTER}</strong> {vehicleNamePlural.E_SCOOTER}</span>
          </p>
        </div>
        <button className="button quiet" type="button" onClick={onClose}>Fechar</button>
      </div>
      {busy && <p className="notice">Já tem uma reserva ou uma viagem em curso.</p>}
      {load.state === 'loading' && <p className="muted" role="status">A procurar veículos neste hub…</p>}
      {load.state === 'error' && (
        <div className="section">
          <p className="form-error" role="alert">{load.message}</p>
          <div className="actions"><button className="button" type="button" onClick={retry}>Tentar outra vez</button></div>
        </div>
      )}
      {load.state === 'ready' && load.vehicles.length === 0 && (
        <div className="section">
          <p>Não há veículos disponíveis neste hub agora.</p>
          <Nearby hubCode={hub.code} onChoose={onChoose} />
        </div>
      )}
      {load.state === 'ready' && load.vehicles.length > 0 && (
        <>
          <h3 className="visually-hidden">{plural(load.vehicles.length, 'veículo disponível', 'veículos disponíveis')}</h3>
          <ul className="vehicles">
            {load.vehicles.map(vehicle => (
              <VehicleRow key={vehicle.code} hubCode={hub.code} vehicle={vehicle} busy={busy}
                          onBooked={onBooked} onStarted={onStarted} />
            ))}
          </ul>
        </>
      )}
    </section>
  )
}

function Nearby({ hubCode, onChoose }: { hubCode: string; onChoose: (code: string) => void }) {
  const [hubs, setHubs]= useState<HubAvailability[] | null>(null)

  useEffect(() => {
    api.get<HubAvailability[]>(`/api/user/vehicles/suggestions?hubCode=${encodeURIComponent(hubCode)}`)
      .then(results => setHubs(results.filter(result => result.vehicles.length > 0)))
      .catch(() => setHubs([]))
  }, [hubCode])

  if (hubs === null) {
    return <p className="muted" role="status">A procurar outros hubs perto…</p>
  }
  if (hubs.length === 0) {
    return <p className="muted">Também não há veículos noutros hubs agora.</p>
  }
  return (
    <>
      <h3>Hubs perto com veículos</h3>
      <ul className="nearby">
        {hubs.map(other => (
          <li key={other.hubCode}>
            <button className="nearby-hub" type="button" onClick={() => onChoose(other.hubCode)}>
              <strong>{other.hubName}</strong>
              <span className="muted num">
                {other.distanceMetres !== null && `${distanceText(other.distanceMetres)}, `}
                {plural(other.vehicles.length, 'veículo', 'veículos')}
              </span>
            </button>
          </li>
        ))}
      </ul>
    </>
  )
}

interface RowProps {
  hubCode: string
  vehicle: AvailableVehicle
  busy: boolean
  onBooked: (booking: Booking) => void
  onStarted: (trip: Trip) => void
}

function VehicleRow({ hubCode, vehicle, busy, onBooked, onStarted }: RowProps) {
  const id= useId()
  const [booking, setBooking]= useState(false)
  const [later, setLater]= useState(false)
  const [bounds, setBounds]= useState({ min: '', max: '' })
  const [startAt, setStartAt]= useState('')
  const [sending, setSending]= useState(false)
  const [error, setError]= useState<string | null>(null)

  async function send<T>(action: () => Promise<T>, done: (result: T) => void) {
    setSending(true)
    setError(null)
    try {
      done(await action())
    } catch (e) {
      setError(messageOf(e))
    } finally {
      setSending(false)
    }
  }

  function chooseLater() {
    const now= Date.now()
    setBounds({ min: localInput(now), max: localInput(now + MAX_ADVANCE_MS) })
    setLater(true)
  }

  function book(event: FormEvent) {
    event.preventDefault()
    const body= later && startAt
      ? { vehicleCode: vehicle.code, startAt: new Date(startAt).toISOString() }
      : { vehicleCode: vehicle.code }
    send(() => api.post<Booking>('/api/user/bookings', body), onBooked)
  }

  function startNow() {
    send(() => api.post<Trip>('/api/user/trips', { hubCode, vehicleCode: vehicle.code }), onStarted)
  }

  return (
    <li className="vehicle">
      <div className="vehicle-line">
        <div>
          <strong>{vehicleName[vehicle.type]}</strong>
          <p className="muted num">{vehicle.code}</p>
        </div>
        <Battery percent={vehicle.batteryPercent} />
      </div>
      {!busy && !booking && (
        <div className="actions">
          <button className="button primary" type="button" onClick={() => setBooking(true)}>Reservar</button>
          <button className="button" type="button" onClick={startNow} disabled={sending}>Usar agora</button>
        </div>
      )}
      {!busy && booking && (
        <form className="form" onSubmit={book}>
          <fieldset className="choice">
            <legend>Quando começa?</legend>
            <label><input type="radio" name={`start-${vehicle.code}`} checked={!later} onChange={() => setLater(false)} />Agora</label>
            <label><input type="radio" name={`start-${vehicle.code}`} checked={later} onChange={chooseLater} />Mais tarde</label>
          </fieldset>
          {later && (
            <div className="field">
              <label htmlFor={`${id}-start`}>Hora de início</label>
              <input id={`${id}-start`} type="datetime-local" required value={startAt} min={bounds.min}
                     max={bounds.max} aria-describedby={`${id}-start-hint`}
                     onChange={e => setStartAt(e.target.value)} />
              <small id={`${id}-start-hint`}>Até 24 horas a partir de agora. O veículo fica guardado 20 minutos depois do início.</small>
            </div>
          )}
          <div className="actions">
            <button className="button primary" type="submit" disabled={sending}>
              {sending ? 'A reservar…' : 'Confirmar reserva'}
            </button>
            <button className="button quiet" type="button" onClick={() => setBooking(false)}>Voltar</button>
          </div>
        </form>
      )}
      {error && <p className="form-error" role="alert">{error}</p>}
    </li>
  )
}

function localInput(ms: number): string {
  const date= new Date(ms)
  const pad= (n: number) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`
}
