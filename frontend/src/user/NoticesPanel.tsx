import { useEffect, useState } from 'react'
import { api, messageOf } from '../api/client'
import type { Charge, Notification } from '../api/types'
import { clockTime, dayAndTime } from './format'
import { PayButton } from './PayButton'
import { useNow } from './useNow'

type Load= { state: 'loading' } | { state: 'error'; message: string } | { state: 'ready'; notifications: Notification[] }

const WHAT: Record<Charge['kind'], string>= {
  TRIP: 'Viagem terminada',
  NO_SHOW: 'Reserva não usada',
  DAMAGE: 'Danos no veículo',
}

interface Props {
  charges: Charge[]
  onPaid: (charge: Charge) => void
}

export function NoticesPanel({ charges, onPaid }: Props) {
  const [load, setLoad]= useState<Load>({ state: 'loading' })
  const now= useNow()

  useEffect(() => {
    api.get<Notification[]>('/api/user/notifications')
      .then(notifications => setLoad({ state: 'ready', notifications }))
      .catch(e => setLoad({ state: 'error', message: messageOf(e) }))
  }, [])

  return (
    <div className="form">
      <section className="section" aria-labelledby="owed-title">
        <h3 id="owed-title">Por pagar</h3>
        {charges.length === 0 && <p className="muted">Não tem pagamentos em falta.</p>}
        {charges.length > 0 && (
          <>
            <ul className="rows">
              {charges.map(charge => (
                <li key={charge.id} className="charge">
                  <div>
                    <strong>{WHAT[charge.kind]}</strong>
                    <span className="muted"> {dayAndTime(charge.createdAt)}</span>
                    <p>
                      {Date.parse(charge.dueAt) < now
                        ? 'Prazo ultrapassado.'
                        : <>Pague até às <span className="num">{clockTime(charge.dueAt)}</span>.</>}
                    </p>
                  </div>
                  <PayButton charge={charge} onPaid={onPaid} />
                </li>
              ))}
            </ul>
            <p className="hint">Até pagar, não pode reservar nem começar viagens.</p>
          </>
        )}
      </section>
      <section className="section" aria-labelledby="notices-title">
        <h3 id="notices-title">Avisos</h3>
        {load.state === 'loading' && <p className="muted" role="status">A carregar os avisos…</p>}
        {load.state === 'error' && <p className="form-error" role="alert">{load.message}</p>}
        {load.state === 'ready' && load.notifications.length === 0 && <p className="muted">Não tem avisos.</p>}
        {load.state === 'ready' && load.notifications.length > 0 && (
          <ul className="rows">
            {load.notifications.map(notice => (
              <li key={notice.id}>
                <span>{notice.message}</span>
                <span className="muted">{dayAndTime(notice.createdAt)}</span>
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  )
}
