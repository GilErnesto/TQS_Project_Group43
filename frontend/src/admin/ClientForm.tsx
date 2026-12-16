import { useState, type FormEvent } from 'react'
import type { ClientTerms, ClientType } from '../api/types'
import { useAction } from '../api/useAction'
import { clientTypeName, decimal } from './labels'

const TYPES= Object.keys(clientTypeName) as ClientType[]

function written(value: number | undefined): string {
  return value === undefined ? '' : String(value).replace('.', ',')
}

export function ClientForm({ title, initial, submit, onSave, onCancel }: {
  title: string
  initial?: ClientTerms
  submit: string
  onSave: (terms: ClientTerms) => Promise<unknown>
  onCancel: () => void
}) {
  const [name, setName]= useState(initial?.name ?? '')
  const [type, setType]= useState<ClientType>(initial?.type ?? 'MUNICIPALITY')
  const [availability, setAvailability]= useState(written(initial?.slaAvailabilityTargetPct))
  const [tickets, setTickets]= useState(written(initial?.slaTicketTargetPct))
  const [commission, setCommission]= useState(written(initial?.commissionPct))
  const [invalid, setInvalid]= useState<string | null>(null)
  const { sending, error, run }= useAction()

  function send(event: FormEvent) {
    event.preventDefault()
    const numbers= [availability, tickets, commission].map(decimal)
    if (!name.trim()) {
      setInvalid('Escreva o nome do cliente.')
      return
    }
    if (numbers.some(value => !Number.isFinite(value) || value < 0 || value > 100)) {
      setInvalid('As metas e a comissão são percentagens de 0 a 100.')
      return
    }
    setInvalid(null)
    const [slaAvailabilityTargetPct, slaTicketTargetPct, commissionPct]= numbers
    run(() => onSave({ name: name.trim(), type, slaAvailabilityTargetPct, slaTicketTargetPct, commissionPct }), () => undefined)
  }

  return (
    <form className="form panel" aria-label={title} onSubmit={send} noValidate>
      <h3>{title}</h3>
      <label className="field">
        Nome
        <input value={name} maxLength={200} autoComplete="organization" onChange={e => setName(e.target.value)} />
      </label>
      <fieldset className="choice">
        <legend>Tipo</legend>
        {TYPES.map(option => (
          <label key={option}>
            <input type="radio" name="client-type" checked={type === option} onChange={() => setType(option)} />
            {clientTypeName[option]}
          </label>
        ))}
      </fieldset>
      <div className="field-row">
        <label className="field">
          Meta de disponibilidade (%)
          <input inputMode="decimal" value={availability} onChange={e => setAvailability(e.target.value)} />
        </label>
        <label className="field">
          Meta de tickets no prazo (%)
          <input inputMode="decimal" value={tickets} onChange={e => setTickets(e.target.value)} />
        </label>
        <label className="field">
          Comissão (%)
          <input inputMode="decimal" value={commission} onChange={e => setCommission(e.target.value)} />
        </label>
      </div>
      {(invalid ?? error) && <p className="form-error" role="alert">{invalid ?? error}</p>}
      <div className="actions">
        <button className="button primary" type="submit" disabled={sending}>{submit}</button>
        <button className="button quiet" type="button" onClick={onCancel}>Cancelar</button>
      </div>
    </form>
  )
}
