import { useCallback, useEffect, useId, useState, type FormEvent } from 'react'
import { ApiError, api, messageOf } from '../api/client'
import { inPortuguese } from '../api/messages'
import type { AvailableVehicle, Booking, HubAvailability, HubOnMap, Trip, VehicleType } from '../api/types'
import type { Point } from '../map/motion'
import { Battery } from './Battery'
import { routeSummary, type ChosenRoute } from './chosenRoute'
import { distanceText, plural, vehicleName, vehicleNamePlural } from './format'
import { PaymentDialog } from './PaymentDialog'

const NO_PAYMENT_METHOD= inPortuguese('Add a payment method before booking a vehicle.')

type Pending= { kind: 'book' | 'trip'; run: () => void }

interface Props {
  hub: HubOnMap
  me?: Point | null
  busy: boolean
  chosen?: ChosenRoute | null
  onBooked: (booking: Booking) => void
  onStarted: (trip: Trip) => void
  onClose: () => void
  onChoose: (code: string) => void
  onRoutes: (vehicle: AvailableVehicle) => void
  onClearRoute?: () => void
}

type Load= { state: 'loading' } | { state: 'error'; message: string } | { state: 'ready'; vehicles: AvailableVehicle[] }

type NearbyLoad= { state: 'loading' } | { state: 'error' } | { state: 'ready'; hubs: HubAvailability[] }

type TypeChoice= 'ALL' | VehicleType

const TYPE_CHOICES: { value: TypeChoice; label: string }[]= [
  { value: 'ALL', label: 'Todos' },
  { value: 'E_BIKE', label: 'Bicicletas' },
  { value: 'E_SCOOTER', label: 'Trotinetes' },
]

const MAX_ADVANCE_MS= 24 * 60 * 60 * 1000

function filterQuery(hubCode: string, type: TypeChoice, me: Point | null): string {
  const params= new URLSearchParams({ hubCode })
  if (type !== 'ALL') {
    params.set('type', type)
  }
  if (me) {
    params.set('lat', String(me.lat))
    params.set('lon', String(me.lon))
  }
  return params.toString()
}

export function HubSheet({ hub, me= null, busy, chosen= null, onBooked, onStarted, onClose, onChoose, onRoutes,
                           onClearRoute }: Props) {
  const [load, setLoad]= useState<Load>({ state: 'loading' })
  const [type, setType]= useState<TypeChoice>('ALL')
  const typeGroup= useId()
  const query= filterQuery(hub.code, type, me)
  const route= !busy && chosen?.hubCode === hub.code ? chosen : null
  const vehicles= load.state === 'ready' ? chosenFirst(load.vehicles, route) : []
  const routeVehicleGone= route !== null && load.state === 'ready' && type === 'ALL'
    && !load.vehicles.some(vehicle => vehicle.code === route.vehicleCode)

  const fetchVehicles= useCallback(() => {
    api.get<HubAvailability[]>(`/api/user/vehicles/search?${query}`)
      .then(results => {
        const vehicles= results.find(result => result.hubCode === hub.code)?.vehicles ?? []
        setLoad({ state: 'ready', vehicles: [...vehicles].sort((a, b) => b.batteryPercent - a.batteryPercent) })
      })
      .catch(e => setLoad({ state: 'error', message: messageOf(e) }))
  }, [hub.code, query])

  useEffect(fetchVehicles, [fetchVehicles])

  function retry() {
    setLoad({ state: 'loading' })
    fetchVehicles()
  }

  function chooseType(next: TypeChoice) {
    setType(next)
    setLoad({ state: 'loading' })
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
      <fieldset className="choice">
        <legend>Tipo de veículo</legend>
        {TYPE_CHOICES.map(choice => (
          <label key={choice.value}>
            <input type="radio" name={typeGroup} checked={type === choice.value} onChange={() => chooseType(choice.value)} />
            {choice.label}
          </label>
        ))}
      </fieldset>
      {load.state === 'loading' && <p className="muted" role="status">A procurar veículos neste hub…</p>}
      {load.state === 'error' && (
        <div className="section">
          <p className="form-error" role="alert">{load.message}</p>
          <div className="actions"><button className="button" type="button" onClick={retry}>Tentar outra vez</button></div>
        </div>
      )}
      {routeVehicleGone && (
        <div className="section" role="status">
          <p>O veículo {route.vehicleCode}, do percurso que escolheu, já não está disponível neste hub. O percurso continua no mapa.</p>
          <div className="actions"><button className="button quiet" type="button" onClick={onClearRoute}>Limpar percurso</button></div>
        </div>
      )}
      {load.state === 'ready' && load.vehicles.length === 0 && (
        <div className="section">
          <p>Não há veículos disponíveis neste hub agora.</p>
          <Nearby query={query} onChoose={onChoose} />
        </div>
      )}
      {load.state === 'ready' && load.vehicles.length > 0 && (
        <>
          <h3 className="visually-hidden">{plural(load.vehicles.length, 'veículo disponível', 'veículos disponíveis')}</h3>
          <ul className="vehicles">
            {vehicles.map(vehicle => (
              <VehicleRow key={vehicle.code} hubCode={hub.code} vehicle={vehicle} busy={busy}
                          chosen={route?.vehicleCode === vehicle.code ? route : null}
                          onBooked={onBooked} onStarted={onStarted} onRoutes={onRoutes} onClearRoute={onClearRoute} />
            ))}
          </ul>
        </>
      )}
    </section>
  )
}

function chosenFirst(vehicles: AvailableVehicle[], route: ChosenRoute | null): AvailableVehicle[] {
  const first= vehicles.filter(vehicle => vehicle.code === route?.vehicleCode)
  return [...first, ...vehicles.filter(vehicle => vehicle.code !== route?.vehicleCode)]
}

function Nearby({ query, onChoose }: { query: string; onChoose: (code: string) => void }) {
  const [nearby, setNearby]= useState<NearbyLoad>({ state: 'loading' })

  const fetchNearby= useCallback(() => {
    api.get<HubAvailability[]>(`/api/user/vehicles/suggestions?${query}`)
      .then(results => setNearby({ state: 'ready', hubs: results.filter(result => result.vehicles.length > 0) }))
      .catch(() => setNearby({ state: 'error' }))
  }, [query])

  useEffect(fetchNearby, [fetchNearby])

  function retry() {
    setNearby({ state: 'loading' })
    fetchNearby()
  }

  if (nearby.state === 'loading') {
    return <p className="muted" role="status">A procurar outros hubs perto…</p>
  }
  if (nearby.state === 'error') {
    return (
      <>
        <p className="form-error" role="alert">Não foi possível procurar outros hubs.</p>
        <div className="actions"><button className="button" type="button" onClick={retry}>Tentar de novo</button></div>
      </>
    )
  }
  if (nearby.hubs.length === 0) {
    return <p className="muted">Também não há veículos noutros hubs agora.</p>
  }
  return (
    <>
      <h3>Hubs perto com veículos</h3>
      <ul className="nearby">
        {nearby.hubs.map(other => (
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
  chosen: ChosenRoute | null
  onBooked: (booking: Booking) => void
  onStarted: (trip: Trip) => void
  onRoutes: (vehicle: AvailableVehicle) => void
  onClearRoute?: () => void
}

function VehicleRow({ hubCode, vehicle, busy, chosen, onBooked, onStarted, onRoutes, onClearRoute }: RowProps) {
  const id= useId()
  const [booking, setBooking]= useState(false)
  const [later, setLater]= useState(false)
  const [bounds, setBounds]= useState({ min: '', max: '' })
  const [startAt, setStartAt]= useState('')
  const [sending, setSending]= useState(false)
  const [error, setError]= useState<string | null>(null)
  const [pending, setPending]= useState<Pending | null>(null)
  const [paying, setPaying]= useState(false)
  const closePayment= useCallback(() => setPaying(false), [])

  async function send<T>(kind: Pending['kind'], action: () => Promise<T>, done: (result: T) => void) {
    setSending(true)
    setError(null)
    setPending(null)
    try {
      done(await action())
    } catch (e) {
      setError(messageOf(e))
      if (e instanceof ApiError && e.status === 409 && e.message === NO_PAYMENT_METHOD) {
        setPending({ kind, run: () => send(kind, action, done) })
        setPaying(true)
      }
    } finally {
      setSending(false)
    }
  }

  function paid() {
    setPaying(false)
    pending?.run()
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
    send('book', () => api.post<Booking>('/api/user/bookings', body), onBooked)
  }

  function startNow() {
    send('trip', () => api.post<Trip>('/api/user/trips', { hubCode, vehicleCode: vehicle.code }), onStarted)
  }

  const what= `${vehicleName[vehicle.type].toLowerCase()} ${vehicle.code}`

  return (
    <li className="vehicle">
      <div className="vehicle-line">
        <div>
          <strong>{vehicleName[vehicle.type]}</strong>
          <p className="muted num">{vehicle.code}</p>
        </div>
        <Battery percent={vehicle.batteryPercent} />
      </div>
      {chosen && (
        <p className="chosen-route">
          <span className="route-on">Percurso escolhido</span>
          <span>{routeSummary(chosen)}, <span className="num">{distanceText(chosen.route.distanceMetres)}</span></span>
        </p>
      )}
      {!busy && !booking && (
        <div className="actions">
          <button className="button primary" type="button" onClick={() => setBooking(true)}>Reservar</button>
          <button className="button" type="button" onClick={startNow} disabled={sending}>Usar agora</button>
          <button className="button quiet" type="button" onClick={() => onRoutes(vehicle)}>{chosen ? 'Mudar percurso' : 'Ver percursos'}</button>
          {chosen && <button className="button quiet" type="button" onClick={onClearRoute}>Limpar percurso</button>}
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
      {pending && !paying && (
        <div className="actions">
          <button className="button" type="button" onClick={() => setPaying(true)}>Adicionar método de pagamento</button>
        </div>
      )}
      {pending && paying && (
        <PaymentDialog
          intro={pending.kind === 'book'
            ? `Adicione um método de pagamento para reservar a ${what}.`
            : `Adicione um método de pagamento para usar a ${what}.`}
          submitLabel={pending.kind === 'book' ? 'Guardar e reservar' : 'Guardar e começar a viagem'}
          onSaved={paid}
          onClose={closePayment} />
      )}
    </li>
  )
}

function localInput(ms: number): string {
  const date= new Date(ms)
  const pad= (n: number) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`
}
