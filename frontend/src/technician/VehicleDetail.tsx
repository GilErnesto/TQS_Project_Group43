import { useId, useState, type FormEvent } from 'react'
import { api } from '../api/client'
import type { ClosedTicket, FaultAlert, Severity, TicketView, VehicleToRepair } from '../api/types'
import { useAction } from '../api/useAction'
import { dayAndTime, vehicleName } from '../user/format'
import { afterClosing, faultName, severityName, timeLeftText, urgencyClass, whoHasIt } from './labels'
import { FaultSelect, SeverityChoice } from './TicketFields'

interface Props {
  vehicle: VehicleToRepair
  alert: FaultAlert | null
  me: string
  onChanged: () => void
  onClose: () => void
}

export function VehicleDetail({ vehicle, alert, me, onChanged, onClose }: Props) {
  const [closed, setClosed]= useState<ClosedTicket | null>(null)
  const ticket= vehicle.ticket
  const where= vehicle.hubCode ? `hub ${vehicle.hubCode}` : 'fora de um hub'

  function finished(result: ClosedTicket) {
    setClosed(result)
    onChanged()
  }

  return (
    <section className="hub-panel" aria-labelledby="vehicle-title">
      <div className="sheet-head">
        <div>
          <h2 id="vehicle-title" className="num">{vehicle.code}</h2>
          <p>{vehicleName[vehicle.type]}, {where}</p>
        </div>
        <button className="button quiet" type="button" onClick={onClose}>Voltar à lista</button>
      </div>
      <dl className="facts">
        <dt>Avaria</dt>
        <dd>{faultName(vehicle.faultCode)}</dd>
        <dt>Última leitura</dt>
        <dd>{vehicle.lastReadingAt ? dayAndTime(vehicle.lastReadingAt) : 'Sem leituras. No mapa aparece no hub.'}</dd>
        {ticket && !closed && (
          <>
            <dt>Gravidade</dt>
            <dd>{severityName[ticket.severity]}</dd>
            <dt>Prazo</dt>
            <dd>
              <span className="num">{dayAndTime(ticket.slaDeadline)}</span>
              <span className={`due num ${urgencyClass(ticket)}`}>{timeLeftText(ticket.timeLeft)}</span>
            </dd>
          </>
        )}
      </dl>
      {closed && <Outcome closed={closed} />}
      {!closed && !ticket && <OpenTicket vehicle={vehicle} alert={alert} onOpened={onChanged} />}
      {!closed && ticket && <TicketActions ticket={ticket} me={me} onTaken={onChanged} onClosed={finished} />}
    </section>
  )
}

function OpenTicket({ vehicle, alert, onOpened }: { vehicle: VehicleToRepair; alert: FaultAlert | null; onOpened: () => void }) {
  const { sending, error, run }= useAction()
  const [fault, setFault]= useState('')
  const [severity, setSeverity]= useState<Severity | null>(null)
  const knownFault= alert?.faultCode ?? vehicle.faultCode

  function open(event: FormEvent) {
    event.preventDefault()
    if (!severity) {
      return
    }
    run(() => alert
      ? api.post(`/api/technician/alerts/${alert.id}/ticket`, { severity })
      : api.post('/api/technician/tickets', { vehicleCode: vehicle.code, faultCode: knownFault ?? fault, severity }),
    onOpened)
  }

  return (
    <form className="form section" onSubmit={open}>
      <h3>Abrir ticket</h3>
      {!knownFault && <FaultSelect value={fault} onChange={setFault} />}
      <SeverityChoice value={severity} onChange={setSeverity} />
      {error && <p className="form-error" role="alert">{error}</p>}
      <div className="actions">
        <button className="button primary" type="submit" disabled={sending}>{sending ? 'A abrir…' : 'Abrir ticket'}</button>
      </div>
    </form>
  )
}

interface ActionsProps {
  ticket: TicketView
  me: string
  onTaken: () => void
  onClosed: (closed: ClosedTicket) => void
}

function TicketActions({ ticket, me, onTaken, onClosed }: ActionsProps) {
  const { sending, error, run }= useAction()
  const [closing, setClosing]= useState(false)
  const mine= ticket.assignee?.id === me

  if (ticket.assignee && !mine) {
    return <p className="section">Está com {ticket.assignee.name}.</p>
  }
  if (closing) {
    return <CloseForm ticket={ticket} onClosed={onClosed} onBack={() => setClosing(false)} />
  }
  return (
    <div className="section">
      <p>{whoHasIt(ticket, me)}.</p>
      {error && <p className="form-error" role="alert">{error}</p>}
      <div className="actions">
        {mine ? (
          <button className="button primary" type="button" onClick={() => setClosing(true)}>Fechar ticket</button>
        ) : (
          <button className="button primary" type="button" disabled={sending}
                  onClick={() => run(() => api.post(`/api/technician/tickets/${ticket.id}/assign-to-me`), onTaken)}>
            {sending ? 'A guardar…' : 'Ficar com este ticket'}
          </button>
        )}
      </div>
    </div>
  )
}

function CloseForm({ ticket, onClosed, onBack }: { ticket: TicketView; onClosed: (closed: ClosedTicket) => void; onBack: () => void }) {
  const { sending, error, run }= useAction()
  const [repairNotes, setRepairNotes]= useState('')
  const [damageCause, setDamageCause]= useState('')
  const repairId= useId()
  const causeId= useId()

  function close(event: FormEvent) {
    event.preventDefault()
    run(() => api.post<ClosedTicket>(`/api/technician/tickets/${ticket.id}/close`, { repairNotes, damageCause }), onClosed)
  }

  return (
    <form className="form section" onSubmit={close}>
      <h3>Fechar ticket</h3>
      <div className="field">
        <label htmlFor={repairId}>O que foi reparado</label>
        <textarea id={repairId} required rows={3} value={repairNotes} onChange={e => setRepairNotes(e.target.value)} />
      </div>
      <div className="field">
        <label htmlFor={causeId}>Causa da avaria</label>
        <textarea id={causeId} required rows={2} value={damageCause} onChange={e => setDamageCause(e.target.value)} />
      </div>
      {error && <p className="form-error" role="alert">{error}</p>}
      <div className="actions">
        <button className="button primary" type="submit" disabled={sending}>{sending ? 'A fechar…' : 'Registar e fechar'}</button>
        <button className="button" type="button" onClick={onBack}>Voltar</button>
      </div>
    </form>
  )
}

function Outcome({ closed }: { closed: ClosedTicket }) {
  return (
    <div className="status-card" role="status">
      <p><strong>{closed.closedWithinSla ? 'Fechado dentro do prazo.' : 'Fechado depois do prazo.'}</strong></p>
      <p>{afterClosing(closed.vehicleState)}</p>
    </div>
  )
}
