import { useEffect, useState, type FormEvent } from 'react'
import { api, messageOf } from '../api/client'
import type { RecurringBooking, VehicleType, Weekday } from '../api/types'
import { useAction } from '../api/useAction'
import { dayAndTime, vehicleName } from './format'

interface HubChoice {
  code: string
  name: string
}

type Load<T>= { state: 'loading' } | { state: 'error'; message: string } | { state: 'ready'; data: T }
type Settled<T>= Exclude<Load<T>, { state: 'loading' }>

const DAYS: [Weekday, string][]= [
  ['MONDAY', 'Segunda'],
  ['TUESDAY', 'Terça'],
  ['WEDNESDAY', 'Quarta'],
  ['THURSDAY', 'Quinta'],
  ['FRIDAY', 'Sexta'],
  ['SATURDAY', 'Sábado'],
  ['SUNDAY', 'Domingo'],
]
const ORDER= DAYS.map(([day]) => day)
const DAY_NAME= Object.fromEntries(DAYS) as Record<Weekday, string>
const STATUS: Record<RecurringBooking['status'], string>= { ACTIVE: 'Ativa', PAUSED: 'Em pausa', DELETED: 'Apagada' }
const TYPES: VehicleType[]= ['E_BIKE', 'E_SCOOTER']

function useLoad<T>(path: string) {
  const [attempt, setAttempt]= useState(0)
  const [result, setResult]= useState<Settled<T> | null>(null)
  const load: Load<T>= result ?? { state: 'loading' }

  useEffect(() => {
    let current= true
    api.get<T>(path)
      .then(data => current && setResult({ state: 'ready', data }))
      .catch(e => current && setResult({ state: 'error', message: messageOf(e) }))
    return () => {
      current= false
    }
  }, [path, attempt])

  function reload() {
    if (result?.state === 'error') {
      setResult(null)
    }
    setAttempt(n => n + 1)
  }

  return { load, reload }
}

function NewRecurring({ hubs, onCreated }: { hubs: Load<HubChoice[]>; onCreated: () => void }) {
  const [hubCode, setHubCode]= useState('')
  const [type, setType]= useState<VehicleType | ''>('')
  const [days, setDays]= useState<Weekday[]>([])
  const [time, setTime]= useState('')
  const [consent, setConsent]= useState(false)
  const { sending, error, run }= useAction()

  function toggle(day: Weekday) {
    setDays(current => current.includes(day) ? current.filter(d => d !== day) : [...current, day])
  }

  function submit(event: FormEvent) {
    event.preventDefault()
    const body= { hubCode, vehicleType: type || null, days: [...days].sort((a, b) => ORDER.indexOf(a) - ORDER.indexOf(b)), time, consent }
    run(() => api.post<RecurringBooking>('/api/user/recurring-bookings', body), () => {
      setDays([])
      setConsent(false)
      onCreated()
    })
  }

  return (
    <form className="form" onSubmit={submit}>
      <h3>Nova reserva semanal</h3>
      <label className="field">
        <span>Hub</span>
        <select value={hubCode} required onChange={e => setHubCode(e.target.value)}>
          <option value="">Escolha um hub</option>
          {hubs.state === 'ready' && hubs.data.map(hub => <option key={hub.code} value={hub.code}>{hub.name} ({hub.code})</option>)}
        </select>
      </label>
      {hubs.state === 'error' && <p className="form-error" role="alert">{hubs.message}</p>}
      <label className="field">
        <span>Tipo de veículo</span>
        <select value={type} onChange={e => setType(e.target.value as VehicleType | '')}>
          <option value="">Qualquer veículo</option>
          {TYPES.map(value => <option key={value} value={value}>{vehicleName[value]}</option>)}
        </select>
      </label>
      <fieldset className="choice">
        <legend>Dias da semana</legend>
        {DAYS.map(([day, label]) => (
          <label key={day}>
            <input type="checkbox" checked={days.includes(day)} onChange={() => toggle(day)} />
            {label}
          </label>
        ))}
      </fieldset>
      <label className="field">
        <span>Hora</span>
        <input type="time" required value={time} onChange={e => setTime(e.target.value)} />
      </label>
      <label className="check">
        <input type="checkbox" checked={consent} onChange={e => setConsent(e.target.checked)} />
        Autorizo a PenedoMove a fazer estas reservas em meu nome.
      </label>
      {error && <p className="form-error" role="alert">{error}</p>}
      <div className="actions">
        <button className="button primary" type="submit" disabled={sending}>Criar reserva semanal</button>
      </div>
    </form>
  )
}

function Row({ booking, onChanged }: { booking: RecurringBooking; onChanged: () => void }) {
  const { sending, error, run }= useAction()
  const paused= booking.status === 'PAUSED'
  const base= `/api/user/recurring-bookings/${booking.id}`
  const days= [...booking.days].sort((a, b) => ORDER.indexOf(a) - ORDER.indexOf(b)).map(day => DAY_NAME[day]).join(', ')

  return (
    <li aria-label={booking.hubCode}>
      <div className="row-main">
        <span>{booking.hubCode}, {booking.vehicleType ? vehicleName[booking.vehicleType].toLowerCase() : 'qualquer veículo'}</span>
        <span>{STATUS[booking.status]}</span>
      </div>
      <div className="row-line">
        <span className="num">{days}, às {booking.time.slice(0, 5)}</span>
        {booking.nextStartAt && <span className="muted num">Próxima: {dayAndTime(booking.nextStartAt)}</span>}
      </div>
      <div className="row-actions">
        <button className="button" type="button" disabled={sending}
                onClick={() => run(() => api.post<RecurringBooking>(`${base}/${paused ? 'resume' : 'pause'}`), onChanged)}>
          {paused ? 'Retomar' : 'Pausar'}
        </button>
        <button className="button danger" type="button" disabled={sending}
                onClick={() => run(() => api.del<void>(base), onChanged)}>
          Apagar
        </button>
      </div>
      {error && <p className="form-error" role="alert">{error}</p>}
    </li>
  )
}

export function RecurringPanel() {
  const hubs= useLoad<HubChoice[]>('/api/user/hubs/map')
  const list= useLoad<RecurringBooking[]>('/api/user/recurring-bookings')
  const [done, setDone]= useState<string | null>(null)
  const bookings= list.load.state === 'ready' ? list.load.data.filter(booking => booking.status !== 'DELETED') : []

  return (
    <div className="form">
      <p className="muted">
        A reserva é feita 24 horas antes, no dia e à hora que escolher. Se não tiver método de pagamento ou tiver
        cobranças por pagar, essa reserva é ignorada e recebe um aviso.
      </p>
      <NewRecurring hubs={hubs.load} onCreated={() => {
        setDone('Reserva semanal criada.')
        list.reload()
      }} />
      {done && <p className="notice" role="status">{done}</p>}
      <section aria-labelledby="recurring-list">
        <h3 id="recurring-list">As suas reservas semanais</h3>
        {list.load.state === 'loading' && <p className="muted" role="status">A carregar as reservas…</p>}
        {list.load.state === 'error' && (
          <div className="form">
            <p className="form-error" role="alert">{list.load.message}</p>
            <div className="actions">
              <button className="button" type="button" onClick={list.reload}>Tentar outra vez</button>
            </div>
          </div>
        )}
        {list.load.state === 'ready' && bookings.length === 0 && <p className="section">Ainda não tem reservas semanais.</p>}
        {list.load.state === 'ready' && bookings.length > 0 && (
          <ul className="rows">
            {bookings.map(booking => (
              <Row key={booking.id} booking={booking} onChanged={() => {
                setDone(null)
                list.reload()
              }} />
            ))}
          </ul>
        )}
      </section>
    </div>
  )
}
