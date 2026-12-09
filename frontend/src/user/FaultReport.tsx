import { useId, useState, type FormEvent } from 'react'
import { api } from '../api/client'
import type { Severity, TicketView } from '../api/types'
import { useAction } from '../api/useAction'
import { FaultSelect } from '../technician/TicketFields'

interface Props {
  tripId: string
  vehicleCode: string
  onReported?: (ticket: TicketView) => void
}

export function FaultReport({ tripId, vehicleCode, onReported }: Props) {
  const { sending, error, run }= useAction()
  const [open, setOpen]= useState(false)
  const [reported, setReported]= useState(false)
  const [fault, setFault]= useState('')
  const [severity, setSeverity]= useState<Severity | null>(null)
  const titleId= useId()
  const choice= useId()

  function send(event: FormEvent) {
    event.preventDefault()
    if (!severity) {
      return
    }
    run(() => api.post<TicketView>('/api/user/faults', { tripId, faultCode: fault, severity }), ticket => {
      setReported(true)
      onReported?.(ticket)
    })
  }

  if (reported) {
    return <p role="status">Avaria reportada. A manutenção já foi avisada e o {vehicleCode} fica fora de serviço até ser reparado.</p>
  }
  if (!open) {
    return <button className="button quiet" type="button" onClick={() => setOpen(true)}>Reportar avaria</button>
  }
  return (
    <form className="form" aria-labelledby={titleId} onSubmit={send}>
      <h3 id={titleId}>Reportar avaria do {vehicleCode}</h3>
      <FaultSelect value={fault} onChange={setFault} />
      <fieldset className="choice">
        <legend>Como está o veículo?</legend>
        <label>
          <input type="radio" name={choice} required checked={severity === 'BLOCKING'} onChange={() => setSeverity('BLOCKING')} />
          Não dá para andar
        </label>
        <label>
          <input type="radio" name={choice} required checked={severity === 'MINOR'} onChange={() => setSeverity('MINOR')} />
          Dá para andar, mas tem uma avaria
        </label>
      </fieldset>
      {error && <p className="form-error" role="alert">{error}</p>}
      <div className="actions">
        <button className="button primary" type="submit" disabled={sending}>{sending ? 'A enviar…' : 'Enviar reporte'}</button>
        <button className="button quiet" type="button" onClick={() => setOpen(false)}>Cancelar</button>
      </div>
    </form>
  )
}
