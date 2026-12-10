import { useId, useState, type FormEvent } from 'react'
import { api } from '../api/client'
import type { Severity } from '../api/types'
import { useAction } from '../api/useAction'
import { FaultSelect, SeverityChoice } from './TicketFields'

export function ManualTicketForm({ onOpened, onCancel }: { onOpened: (code: string) => void; onCancel: () => void }) {
  const { sending, error, run }= useAction()
  const [code, setCode]= useState('')
  const [fault, setFault]= useState('')
  const [severity, setSeverity]= useState<Severity | null>(null)
  const codeId= useId()
  const hintId= useId()

  function open(event: FormEvent) {
    event.preventDefault()
    if (!severity) {
      return
    }
    const vehicleCode= code.trim().toUpperCase()
    run(() => api.post('/api/technician/tickets', { vehicleCode, faultCode: fault, severity }), () => onOpened(vehicleCode))
  }

  return (
    <form className="form" onSubmit={open} aria-labelledby="manual-title">
      <div className="sheet-head">
        <h2 id="manual-title">Ticket para outro veículo</h2>
        <button className="button quiet" type="button" onClick={onCancel}>Cancelar</button>
      </div>
      <div className="field">
        <label htmlFor={codeId}>Código do veículo</label>
        <input id={codeId} required autoCapitalize="characters" autoComplete="off" aria-describedby={hintId}
               value={code} onChange={e => setCode(e.target.value)} />
        <small id={hintId}>Está na placa do veículo, por exemplo EB-001. O veículo passa a estar em manutenção.</small>
      </div>
      <FaultSelect value={fault} onChange={setFault} />
      <SeverityChoice value={severity} onChange={setSeverity} />
      {error && <p className="form-error" role="alert">{error}</p>}
      <div className="actions">
        <button className="button primary" type="submit" disabled={sending}>{sending ? 'A abrir…' : 'Abrir ticket'}</button>
      </div>
    </form>
  )
}
