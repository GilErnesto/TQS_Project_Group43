import { useState, type FormEvent } from 'react'
import { api } from '../api/client'
import type { Booking, Cancellation, Charge, HubOnMap, Trip } from '../api/types'
import { useAction } from '../api/useAction'
import { FaultReport } from './FaultReport'
import { clockTime, duration, euros } from './format'
import { PayButton } from './PayButton'
import { useNow } from './useNow'

const FREE_CANCELLATION_MS= 15 * 60 * 1000

interface BookingProps {
  booking: Booking
  hubName: string
  onStarted: (trip: Trip) => void
  onCancelled: (cancellation: Cancellation) => void
}

export function BookingCard({ booking, hubName, onStarted, onCancelled }: BookingProps) {
  const now= useNow()
  const { sending, error, run }= useAction()
  const startAt= Date.parse(booking.startAt)
  const holdUntil= Date.parse(booking.holdUntil)
  const started= now >= startAt
  const cancelCosts= now >= startAt - FREE_CANCELLATION_MS

  return (
    <section className="status-card" aria-labelledby="booking-title">
      <div>
        <h2 id="booking-title">Reserva do veículo {booking.vehicleCode}</h2>
        <p>No hub {hubName}</p>
      </div>
      {started ? (
        <div>
          <p className="clock" aria-hidden="true">{duration(holdUntil - now)}</p>
          <p>Guardado até às <span className="num">{clockTime(booking.holdUntil)}</span>. Comece a viagem no hub antes disso.</p>
        </div>
      ) : (
        <p>Começa às <strong className="num">{clockTime(booking.startAt)}</strong>. Pode começar a viagem a partir dessa hora.</p>
      )}
      {cancelCosts && <p>Cancelar agora tem custo: já passou o limite de 15 minutos antes do início.</p>}
      <div className="actions">
        {started && (
          <button className="button" type="button" disabled={sending}
                  onClick={() => run(() => api.post<Trip>('/api/user/trips', { hubCode: booking.hubCode, vehicleCode: booking.vehicleCode }), onStarted)}>
            Começar viagem
          </button>
        )}
        <button className="button danger" type="button" disabled={sending}
                onClick={() => run(() => api.del<Cancellation>('/api/user/bookings/current'), onCancelled)}>
          Cancelar reserva
        </button>
      </div>
      {error && <p className="form-error" role="alert">{error}</p>}
    </section>
  )
}

interface TripProps {
  trip: Trip
  hubs: HubOnMap[]
  onEnded: (trip: Trip) => void
}

export function TripCard({ trip, hubs, onEnded }: TripProps) {
  const now= useNow()
  const { sending, error, run }= useAction()
  const [ending, setEnding]= useState(false)
  const [hubCode, setHubCode]= useState(hubs[0]?.code ?? '')

  function end(event: FormEvent) {
    event.preventDefault()
    run(() => api.post<Trip>('/api/user/trips/current/end', { hubCode }), onEnded)
  }

  return (
    <section className="status-card" aria-labelledby="trip-title">
      <div>
        <h2 id="trip-title">Em viagem com {trip.vehicleCode}</h2>
        <p>Saiu do hub {trip.startHubCode} às <span className="num">{clockTime(trip.startedAt)}</span></p>
      </div>
      <p className="clock">{duration(now - Date.parse(trip.startedAt))}</p>
      {!ending && (
        <div className="actions">
          <button className="button" type="button" onClick={() => setEnding(true)}>Terminar viagem</button>
        </div>
      )}
      {ending && (
        <form className="form" onSubmit={end}>
          <div className="field">
            <label htmlFor="end-hub">Hub onde deixa o veículo</label>
            <select id="end-hub" value={hubCode} aria-describedby="end-hub-hint" onChange={e => setHubCode(e.target.value)}>
              {hubs.map(hub => <option key={hub.code} value={hub.code}>{hub.name}</option>)}
            </select>
            <small id="end-hub-hint">Estacione no hub antes de terminar. A viagem é cobrada por minuto até aqui.</small>
          </div>
          <div className="actions">
            <button className="button primary" type="submit" disabled={sending || !hubCode}>
              {sending ? 'A terminar…' : 'Terminar aqui'}
            </button>
            <button className="button quiet" type="button" onClick={() => setEnding(false)}>Continuar a viagem</button>
          </div>
        </form>
      )}
      {error && <p className="form-error" role="alert">{error}</p>}
    </section>
  )
}

interface ReceiptProps {
  trip: Trip
  charge: Charge | null
  onPaid: (charge: Charge) => void
  onLater: () => void
  onClose: () => void
}

export function Receipt({ trip, charge, onPaid, onLater, onClose }: ReceiptProps) {
  const [paid, setPaid]= useState(false)
  const toPay= charge !== null && !paid

  return (
    <section className="section" aria-labelledby="receipt-title">
      <h2 id="receipt-title">Viagem terminada no hub {trip.endHubCode}</h2>
      <dl className="receipt">
        <dt>Tempo cobrado</dt>
        <dd>{trip.billedMinutes} min</dd>
        <dt>Tarifa ({euros(trip.pricePerMinute)} por minuto)</dt>
        <dd>{euros(trip.normalAmount)}</dd>
        <dt>Tempo extra ({trip.overtimeMinutes ?? 0} min)</dt>
        <dd>{euros(trip.overtimeAmount)}</dd>
        <dt className="total">Total</dt>
        <dd className="total">{euros(trip.finalAmount)}</dd>
      </dl>
      {paid && <p role="status">Pagamento feito. Já pode reservar outra vez.</p>}
      {charge === null && (trip.finalAmount ?? 0) > 0 && <p role="status">Valor cobrado ao seu método de pagamento.</p>}
      <div className="actions">
        {charge && toPay && (
          <PayButton charge={charge} onPaid={paidCharge => { setPaid(true); onPaid(paidCharge) }} />
        )}
        {toPay && <button className="button quiet" type="button" onClick={onLater}>Pagar mais tarde</button>}
        {!toPay && <button className="button primary" type="button" onClick={onClose}>Fechar</button>}
      </div>
      <FaultReport tripId={trip.id} vehicleCode={trip.vehicleCode} />
    </section>
  )
}
