import { useId } from 'react'
import type { Severity } from '../api/types'
import { FAULTS } from './labels'

export function FaultSelect({ value, onChange }: { value: string; onChange: (value: string) => void }) {
  const id= useId()
  return (
    <div className="field">
      <label htmlFor={id}>Tipo de avaria</label>
      <select id={id} required value={value} onChange={e => onChange(e.target.value)}>
        <option value="" disabled>Escolha a avaria</option>
        {FAULTS.map(([code, name]) => <option key={code} value={code}>{name}</option>)}
      </select>
    </div>
  )
}

export function SeverityChoice({ value, onChange }: { value: Severity | null; onChange: (value: Severity) => void }) {
  const name= useId()
  return (
    <fieldset className="choice">
      <legend>Gravidade</legend>
      <label>
        <input type="radio" name={name} required checked={value === 'BLOCKING'} onChange={() => onChange('BLOCKING')} />
        Não pode ser usado (prazo de 24 h)
      </label>
      <label>
        <input type="radio" name={name} required checked={value === 'MINOR'} onChange={() => onChange('MINOR')} />
        Avaria menor (prazo de 72 h)
      </label>
    </fieldset>
  )
}
