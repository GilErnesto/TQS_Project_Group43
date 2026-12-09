import { useEffect, useState } from 'react'
import { api, messageOf } from '../api/client'
import type { Notification } from '../api/types'
import { dayAndTime } from './format'

type Load= { state: 'loading' } | { state: 'error'; message: string } | { state: 'ready'; notifications: Notification[] }

interface Props {
  locateOnOpen: boolean
  onLocateOnOpen: (on: boolean) => void
  onLogout: () => void
}

export function SettingsPanel({ locateOnOpen, onLocateOnOpen, onLogout }: Props) {
  const [load, setLoad]= useState<Load>({ state: 'loading' })

  useEffect(() => {
    api.get<Notification[]>('/api/user/notifications')
      .then(notifications => setLoad({ state: 'ready', notifications }))
      .catch(e => setLoad({ state: 'error', message: messageOf(e) }))
  }, [])

  return (
    <div className="form">
      <section className="section" aria-labelledby="location-title">
        <h3 id="location-title">Localização</h3>
        <label className="check">
          <input type="checkbox" checked={locateOnOpen} onChange={e => onLocateOnOpen(e.target.checked)} />
          Mostrar onde estou ao abrir o mapa
        </label>
        <p className="hint">A posição fica só neste dispositivo e serve para centrar o mapa.</p>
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
      <button className="button" type="button" onClick={onLogout}>Terminar sessão</button>
    </div>
  )
}
