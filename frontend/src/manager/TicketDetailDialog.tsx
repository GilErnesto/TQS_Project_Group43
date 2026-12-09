import { useEffect, useRef, useState } from 'react'
import { createPortal } from 'react-dom'
import { api, messageOf } from '../api/client'
import type { ClientTicket, ClientTicketDetail } from '../api/types'
import { faultName, severityName } from '../technician/labels'
import { dayAndTime } from '../user/format'

type Load= { state: 'loading' } | { state: 'error'; message: string } | { state: 'ready'; detail: ClientTicketDetail }

interface Props {
  ticket: ClientTicket
  onClose: () => void
}

export function TicketDetailDialog({ ticket, onClose }: Props) {
  const closeRef= useRef<HTMLButtonElement>(null)
  const [load, setLoad]= useState<Load>({ state: 'loading' })

  useEffect(() => {
    closeRef.current?.focus()
    function onKey(event: KeyboardEvent) {
      if (event.key === 'Escape') {
        onClose()
      }
    }
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [onClose])

  useEffect(() => {
    let current= true
    api.get<ClientTicketDetail>(`/api/client/tickets/${ticket.id}`)
      .then(detail => current && setLoad({ state: 'ready', detail }))
      .catch(e => current && setLoad({ state: 'error', message: messageOf(e) }))
    return () => {
      current= false
    }
  }, [ticket.id])

  return createPortal(
    <>
      <button className="backdrop" type="button" tabIndex={-1} aria-hidden="true" onClick={onClose} />
      <div className="modal" role="dialog" aria-modal="true" aria-labelledby="ticket-detail-title">
        <div className="drawer-head">
          <span />
          <h2 id="ticket-detail-title">Ticket fechado do {ticket.vehicleCode}</h2>
          <button ref={closeRef} className="button quiet" type="button" onClick={onClose}>Fechar</button>
        </div>
        <div className="drawer-body">
          <Summary ticket={ticket} />
          {load.state === 'loading' && <p className="muted" role="status">A carregar os detalhes…</p>}
          {load.state === 'error' && <p className="form-error" role="alert">{load.message}</p>}
          {load.state === 'ready' && (
            <>
              <section className="section">
                <h3>O que foi reparado</h3>
                <p className="notes">{load.detail.repairNotes || 'Sem notas.'}</p>
              </section>
              <section className="section">
                <h3>Causa do dano</h3>
                <p className="notes">{load.detail.damageCause || 'Sem causa indicada.'}</p>
              </section>
            </>
          )}
        </div>
      </div>
    </>,
    document.body,
  )
}

function Summary({ ticket }: { ticket: ClientTicket }) {
  return (
    <dl className="receipt">
      <dt>Avaria</dt>
      <dd>{faultName(ticket.faultCode)}, {severityName[ticket.severity].toLowerCase()}</dd>
      {ticket.hubCode && (
        <>
          <dt>Hub</dt>
          <dd className="num">{ticket.hubCode}</dd>
        </>
      )}
      <dt>Aberto</dt>
      <dd className="num">{dayAndTime(ticket.openedAt)}</dd>
      <dt>Prazo</dt>
      <dd className="num">{dayAndTime(ticket.slaDeadline)}</dd>
      {ticket.closedAt && (
        <>
          <dt>Fechado</dt>
          <dd className="num">{dayAndTime(ticket.closedAt)}</dd>
        </>
      )}
      <dt className="total">Resultado</dt>
      <dd className="total">{ticket.closedWithinSla ? 'Fechado dentro do prazo' : 'Fechado fora do prazo'}</dd>
    </dl>
  )
}
