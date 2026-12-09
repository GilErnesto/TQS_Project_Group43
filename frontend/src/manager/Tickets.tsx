import { useEffect, useId, useState } from 'react'
import { api, messageOf } from '../api/client'
import type { ClientTicket } from '../api/types'
import { faultName, severityName } from '../technician/labels'
import { dayAndTime } from '../user/format'
import { useNow } from '../user/useNow'
import { ticketStatusName } from './labels'
import { TicketDetailDialog } from './TicketDetailDialog'

type Show= 'open' | 'closed'
type Load= { state: 'loading' } | { state: 'error'; message: string } | { state: 'ready'; tickets: ClientTicket[] }
type Result= Exclude<Load, { state: 'loading' }> & { key: string }

const QUERY: Record<Show, string>= { open: 'OPEN,ASSIGNED', closed: 'CLOSED' }

function byDeadline(a: ClientTicket, b: ClientTicket) {
  return a.slaDeadline.localeCompare(b.slaDeadline)
}

function byClosing(a: ClientTicket, b: ClientTicket) {
  return (b.closedAt ?? '').localeCompare(a.closedAt ?? '')
}

export function Tickets({ now }: { now?: Date }) {
  const [show, setShow]= useState<Show>('open')
  const [attempt, setAttempt]= useState(0)
  const [result, setResult]= useState<Result | null>(null)
  const [selected, setSelected]= useState<{ ticket: ClientTicket; opener: HTMLElement } | null>(null)
  const name= useId()
  const clock= useNow(60_000)
  const key= `${show}#${attempt}`
  const load: Load= result && result.key === key ? result : { state: 'loading' }

  useEffect(() => {
    let current= true
    api.get<ClientTicket[]>(`/api/client/tickets?status=${QUERY[show]}`)
      .then(tickets => current && setResult({ state: 'ready', tickets, key }))
      .catch(e => current && setResult({ state: 'error', message: messageOf(e), key }))
    return () => {
      current= false
    }
  }, [show, key])

  function closeDetails() {
    selected?.opener.focus()
    setSelected(null)
  }

  const at= new Date(now?.getTime() ?? clock).toISOString()
  const tickets= load.state === 'ready' ? [...load.tickets].sort(show === 'open' ? byDeadline : byClosing) : []

  return (
    <div className="tickets">
      <fieldset className="choice">
        <legend className="visually-hidden">Mostrar tickets</legend>
        <label>
          <input type="radio" name={name} checked={show === 'open'} onChange={() => setShow('open')} />
          <span>Abertos</span>
        </label>
        <label>
          <input type="radio" name={name} checked={show === 'closed'} onChange={() => setShow('closed')} />
          <span>Fechados</span>
        </label>
      </fieldset>
      {load.state === 'loading' && <p className="muted" role="status">A carregar os tickets…</p>}
      {load.state === 'error' && (
        <div className="form">
          <p className="form-error" role="alert">{load.message}</p>
          <div className="actions">
            <button className="button" type="button" onClick={() => setAttempt(n => n + 1)}>Tentar outra vez</button>
          </div>
        </div>
      )}
      {load.state === 'ready' && tickets.length === 0 && (
        <p>{show === 'open' ? 'Não há tickets abertos.' : 'Não há tickets fechados.'}</p>
      )}
      {tickets.length > 0 && (
        <ul className="rows ticket-rows">
          {tickets.map(ticket => {
            const late= ticket.status !== 'CLOSED' && ticket.slaDeadline < at
            return (
              <li key={ticket.id}>
                <div className="row-main">
                  <span className="num">{ticket.vehicleCode}</span>
                  <span>{ticketStatusName[ticket.status]}</span>
                </div>
                <div className="row-line">
                  <span>{faultName(ticket.faultCode)}, {severityName[ticket.severity].toLowerCase()}</span>
                  {ticket.hubCode && <span className="muted num">{ticket.hubCode}</span>}
                </div>
                <div className="row-line">
                  <span className="muted">Prazo <span className="num">{dayAndTime(ticket.slaDeadline)}</span></span>
                  {late && <span className="below">Prazo ultrapassado</span>}
                  {ticket.status === 'CLOSED' && (
                    <span className={ticket.closedWithinSla ? 'on-time' : 'below'}>
                      {ticket.closedWithinSla ? 'Fechado dentro do prazo' : 'Fechado fora do prazo'}
                    </span>
                  )}
                </div>
                {ticket.status === 'CLOSED' && (
                  <div className="actions">
                    <button className="button quiet" type="button" aria-label={`Ver detalhes do ${ticket.vehicleCode}`}
                            onClick={event => setSelected({ ticket, opener: event.currentTarget })}>
                      Ver detalhes
                    </button>
                  </div>
                )}
              </li>
            )
          })}
        </ul>
      )}
      {selected && <TicketDetailDialog ticket={selected.ticket} onClose={closeDetails} />}
    </div>
  )
}
