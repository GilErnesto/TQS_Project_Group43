import { useEffect, useState } from 'react'
import { api, messageOf } from '../api/client'
import type { TripMonth } from '../api/types'
import { currentMonth, dayAndTime, euros, monthName, plural } from './format'

type Load= { state: 'loading' } | { state: 'error'; message: string } | { state: 'ready'; data: TripMonth }

function summary(data: TripMonth): string {
  const trips= plural(data.tripCount, 'viagem', 'viagens')
  return data.noShowFees.length === 0
    ? trips
    : `${trips} e ${plural(data.noShowFees.length, 'taxa de não comparência', 'taxas de não comparência')}`
}

export function HistoryPanel() {
  const [month, setMonth]= useState(currentMonth())
  const [load, setLoad]= useState<Load>({ state: 'loading' })

  useEffect(() => {
    let current= true
    api.get<TripMonth>(`/api/user/trips?month=${month}`)
      .then(data => current && setLoad({ state: 'ready', data }))
      .catch(e => current && setLoad({ state: 'error', message: messageOf(e) }))
    return () => {
      current= false
    }
  }, [month])

  function choose(value: string) {
    if (/^\d{4}-\d{2}$/.test(value) && value !== month) {
      setLoad({ state: 'loading' })
      setMonth(value)
    }
  }

  return (
    <div className="form">
      <label className="field">
        <span>Mês</span>
        <input type="month" value={month} max={currentMonth()}
               onChange={e => choose(e.target.value)} />
      </label>
      {load.state === 'loading' && <p className="muted" role="status">A carregar as viagens…</p>}
      {load.state === 'error' && <p className="form-error" role="alert">{load.message}</p>}
      {load.state === 'ready' && load.data.trips.length === 0 && load.data.noShowFees.length === 0 && (
        <p className="section">Não fez viagens neste mês.</p>
      )}
      {load.state === 'ready' && (load.data.trips.length > 0 || load.data.noShowFees.length > 0) && (
        <section className="section" aria-label={`Viagens de ${monthName(load.data.month)}`}>
          <p className="total-line num">
            {summary(load.data)}, {euros(load.data.totalCharged)} no total
          </p>
          <ul className="rows">
            {load.data.trips.map(trip => (
              <li key={trip.id}>
                <span className="row-main">
                  <span>{trip.startHubCode} para {trip.endHubCode}</span>
                  <span className="num">{euros(trip.finalAmount)}</span>
                </span>
                <span className="muted num">
                  {dayAndTime(trip.startedAt)}, {trip.billedMinutes} min, {trip.vehicleCode}
                  {trip.overtimeAmount > 0 && `, inclui ${euros(trip.overtimeAmount)} de tempo extra`}
                </span>
              </li>
            ))}
            {load.data.noShowFees.map(fee => (
              <li key={fee.bookingId}>
                <span className="row-main">
                  <span>Taxa de não comparência, {fee.vehicleCode}</span>
                  <span className="num">{euros(fee.amount)}</span>
                </span>
                <span className="muted num">{dayAndTime(fee.chargedAt)}, {fee.hubCode}</span>
              </li>
            ))}
          </ul>
        </section>
      )}
    </div>
  )
}
