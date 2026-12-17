import { useState, type FormEvent } from 'react'
import { api } from '../api/client'
import type { Booking, Cancellation, Charge, HubOnMap, Trip } from '../api/types'
import { useAction } from '../api/useAction'
import { routeSummary, type ChosenRoute } from './chosenRoute'
import { FaultReport } from './FaultReport'
import { clockTime, distanceText, duration, euros } from './format'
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
  plannedHub?: string | null
  onEnded: (trip: Trip) => void
}

export function TripCard({ trip, hubs, plannedHub= null, onEnded }: TripProps) {
  const now= useNow()
  const { sending, error, run }= useAction()
  const [ending, setEnding]= useState(false)
  const [pickedHub, setPickedHub]= useState<string | null>(null)
  const planned= hubs.find(hub => hub.code === plannedHub)
  const hubCode= pickedHub ?? planned?.code ?? hubs[0]?.code ?? ''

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
            <select id="end-hub" value={hubCode} aria-describedby="end-hub-hint" onChange={e => setPickedHub(e.target.value)}>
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
      <FaultReport vehicleCode={trip.vehicleCode} />
      {error && <p className="form-error" role="alert">{error}</p>}
    </section>
  )
}

interface RouteProps {
  chosen: ChosenRoute
  riding: string | null
  onVehicle: () => void
  onClear: () => void
}

export function RouteCard({ chosen, riding, onVehicle, onClear }: RouteProps) {
  return (
    <section className="section" aria-labelledby="chosen-route-title">
      <div>
        <h2 id="chosen-route-title">Percurso escolhido</h2>
        <p>{routeSummary(chosen)}, <span className="num">{distanceText(chosen.route.distanceMetres)}</span></p>
        {!riding && <p className="muted">Com o veículo <span className="num">{chosen.vehicleCode}</span></p>}
        {riding && riding !== chosen.vehicleCode && (
          <p>Foi calculado para o <span className="num">{chosen.vehicleCode}</span>. Confirme se a bateria do <span className="num">{riding}</span> chega.</p>
        )}
      </div>
      <div className="actions">
        {!riding && <button className="button primary" type="button" onClick={onVehicle}>Reservar ou usar agora</button>}
        <button className="button quiet" type="button" onClick={onClear}>Limpar percurso</button>
      </div>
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
    </section>
  )
}
