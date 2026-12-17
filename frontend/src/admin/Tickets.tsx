import { useState } from 'react'
import { api } from '../api/client'
import type { AccountRef, AdminClosedTicket, Billing, TicketAssignment, TicketBilling, TicketView, Urgency } from '../api/types'
import { useAction } from '../api/useAction'
import { faultName, severityName, timeLeftText } from '../technician/labels'
import { dayAndTime } from '../user/format'
import { urgencyName } from './labels'
import { Confirm, Done, Loading } from './parts'
import { useResource } from './useResource'

const FILTERS: [Urgency | '', string][]= [
  ['', 'Todos'],
  ['OVERDUE', urgencyName.OVERDUE],
  ['DUE_SOON', urgencyName.DUE_SOON],
  ['ON_TRACK', urgencyName.ON_TRACK],
]

function Assignments({ ticketId }: { ticketId: string }) {
  const { resource, reload }= useResource<TicketAssignment[]>(`/api/admin/tickets/${ticketId}/assignments`)
  return (
    <Loading resource={resource} what="as atribuições" onRetry={reload}>
      {resource.state === 'ready' && (resource.data.length === 0 ? <p>Ninguém pegou neste ticket ainda.</p> : (
        <ul className="plain">
          {resource.data.map(entry => (
            <li key={entry.changedAt}>
              <span className="num">{dayAndTime(entry.changedAt)}</span>: {entry.from ? `de ${entry.from.name} para ${entry.to.name}` : `ficou com ${entry.to.name}`}, por {entry.changedBy.name}
            </li>
          ))}
        </ul>
      ))}
    </Loading>
  )
}

function TicketRow({ ticket, technicians, onAssigned }: {
  ticket: TicketView
  technicians: AccountRef[]
  onAssigned: (ticket: TicketView) => void
}) {
  const [technicianId, setTechnicianId]= useState('')
  const [open, setOpen]= useState(false)
  const { sending, error, run }= useAction()
  const others= technicians.filter(technician => technician.id !== ticket.assignee?.id)
  const late= ticket.urgency === 'OVERDUE'
  const soon= ticket.urgency === 'DUE_SOON'

  return (
    <li aria-label={ticket.vehicleCode}>
      <div className="row-main">
        <span className="num">{ticket.vehicleCode}</span>
        <span className={late ? 'below' : soon ? 'due due-soon' : undefined}>{timeLeftText(ticket.timeLeft)}</span>
      </div>
      <div className="row-line">
        <span>{faultName(ticket.faultCode)}, {severityName[ticket.severity].toLowerCase()}</span>
        <span className="muted num">Prazo {dayAndTime(ticket.slaDeadline)}</span>
      </div>
      <div className="row-line">
        <span className="muted">{ticket.clientName}, {ticket.hubCode ?? 'fora de um hub'}</span>
        <span>{ticket.assignee ? `Com ${ticket.assignee.name}` : 'Sem técnico'}</span>
      </div>
      <div className="row-actions">
        <select value={technicianId} aria-label={`Técnico para ${ticket.vehicleCode}`} onChange={e => setTechnicianId(e.target.value)}>
          <option value="">Escolha um técnico</option>
          {others.map(technician => <option key={technician.id} value={technician.id}>{technician.name}</option>)}
        </select>
        <button className="button" type="button" disabled={sending || !technicianId}
                onClick={() => run(() => api.put<TicketView>(`/api/admin/tickets/${ticket.id}/assignee`, { technicianId }), changed => {
                  setTechnicianId('')
                  onAssigned(changed)
                })}>
          Atribuir
        </button>
      </div>
      {error && <p className="form-error" role="alert">{error}</p>}
      <details onToggle={event => setOpen(event.currentTarget.open)}>
        <summary>Atribuições</summary>
        {open && <Assignments ticketId={ticket.id} />}
      </details>
    </li>
  )
}

function ClosedRow({ ticket, onChanged }: { ticket: AdminClosedTicket; onChanged: (billing: TicketBilling) => void }) {
  const { sending, error, run }= useAction()
  const charged= ticket.billing === 'CHARGED'

  function mark(billing: Billing) {
    run(() => api.put<TicketBilling>(`/api/admin/tickets/${ticket.id}/billing`, { billing }), onChanged)
  }

  return (
    <li aria-label={ticket.vehicleCode}>
      <div className="row-main">
        <span className="num">{ticket.vehicleCode}</span>
        <span className={ticket.closedWithinSla ? undefined : 'below'}>
          {ticket.closedWithinSla ? 'Fechado no prazo' : 'Fechado fora do prazo'}
        </span>
      </div>
      <div className="row-line">
        <span>{faultName(ticket.faultCode)}, {severityName[ticket.severity].toLowerCase()}</span>
        <span className="muted num">Fechado {dayAndTime(ticket.closedAt)}</span>
      </div>
      <span className="muted">{ticket.clientName}, {ticket.hubCode ?? 'fora de um hub'}</span>
      {ticket.repairNotes && <span>Reparação: {ticket.repairNotes}</span>}
      {ticket.damageCause && <span>Causa do dano: {ticket.damageCause}</span>}
      <div className="row-line">
        <strong>{charged && ticket.chargedTrip ? `Cobrada a ${ticket.chargedTrip.user.name}` : 'Reparação gratuita'}</strong>
        {charged && ticket.chargedTrip && <span className="muted num">Viagem de {dayAndTime(ticket.chargedTrip.startedAt)}</span>}
      </div>
      <div className="row-actions">
        {charged ? (
          <button className="button" type="button" disabled={sending} onClick={() => mark('FREE')}>Tornar gratuita</button>
        ) : (
          <Confirm label="Cobrar ao último utilizador" confirm="Sim, cobrar a reparação" disabled={sending}
                   warning="A reparação passa para a pessoa que fez a última viagem antes de o ticket abrir."
                   onConfirm={() => mark('CHARGED')} />
        )}
      </div>
      {error && <p className="form-error" role="alert">{error}</p>}
    </li>
  )
}

function ClosedTickets() {
  const [done, setDone]= useState<string | null>(null)
  const { resource, reload }= useResource<AdminClosedTicket[]>('/api/admin/closed-tickets')
  const list= resource.state === 'ready' ? resource.data : []

  return (
    <>
      <p className="muted">Todos os clientes, do fecho mais recente para o mais antigo. A reparação começa gratuita.</p>
      <Done text={done} />
      <Loading resource={resource} what="os tickets fechados" onRetry={reload}>
        {list.length === 0 ? <p className="panel">Ainda não há tickets fechados.</p> : (
          <ul className="rows panel">
            {list.map(ticket => (
              <ClosedRow key={`${ticket.id}-${ticket.billing}`} ticket={ticket}
                         onChanged={billing => {
                           setDone(billing.billing === 'CHARGED' && billing.chargedTrip
                             ? `Reparação de ${billing.vehicleCode} cobrada a ${billing.chargedTrip.user.name}.`
                             : `Reparação de ${billing.vehicleCode} fica gratuita.`)
                           reload()
                         }} />
            ))}
          </ul>
        )}
      </Loading>
    </>
  )
}

function OpenTickets() {
  const [filter, setFilter]= useState<Urgency | ''>('')
  const [done, setDone]= useState<string | null>(null)
  const tickets= useResource<TicketView[]>(filter ? `/api/admin/tickets?urgency=${filter}` : '/api/admin/tickets')
  const technicians= useResource<AccountRef[]>('/api/admin/technicians')
  const list= tickets.resource.state === 'ready' ? tickets.resource.data : []

  return (
    <>
      <p className="muted">Todos os clientes, com o prazo mais próximo primeiro.</p>
      <fieldset className="choice">
        <legend>Prazo</legend>
        {FILTERS.map(([value, label]) => (
          <label key={label}>
            <input type="radio" name="ticket-filter" checked={filter === value} onChange={() => setFilter(value)} />
            {label}
          </label>
        ))}
      </fieldset>
      <Done text={done} />
      <Loading resource={tickets.resource} what="os tickets" onRetry={tickets.reload}>
        {list.length === 0 ? <p className="panel">Não há tickets abertos com este prazo.</p> : (
          <ul className="rows panel">
            {list.map(ticket => (
              <TicketRow key={`${ticket.id}-${ticket.assignee?.id}`} ticket={ticket}
                         technicians={technicians.resource.state === 'ready' ? technicians.resource.data : []}
                         onAssigned={changed => {
                           setDone(`${changed.vehicleCode} está agora com ${changed.assignee?.name}.`)
                           tickets.reload()
                         }} />
            ))}
          </ul>
        )}
      </Loading>
    </>
  )
}

export function Tickets() {
  const [view, setView]= useState<'open' | 'closed'>('open')

  return (
    <div className="stack">
      <h2>{view === 'open' ? 'Tickets abertos' : 'Tickets fechados'}</h2>
      <fieldset className="choice">
        <legend>Ver</legend>
        <label><input type="radio" name="ticket-view" checked={view === 'open'} onChange={() => setView('open')} />Abertos</label>
        <label><input type="radio" name="ticket-view" checked={view === 'closed'} onChange={() => setView('closed')} />Fechados</label>
      </fieldset>
      {view === 'open' ? <OpenTickets /> : <ClosedTickets />}
    </div>
  )
}
