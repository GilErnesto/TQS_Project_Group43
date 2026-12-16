import { useState } from 'react'
import { api } from '../api/client'
import type { RefundedCharge } from '../api/types'
import { useAction } from '../api/useAction'
import { dayAndTime, euros } from '../user/format'
import { Confirm, Done } from './parts'

export function Refunds() {
  const [chargeId, setChargeId]= useState('')
  const [done, setDone]= useState<string | null>(null)
  const { sending, error, run }= useAction()
  const id= chargeId.trim()

  function refund() {
    run(() => api.post<RefundedCharge>(`/api/admin/charges/${encodeURIComponent(id)}/refund`), refunded => {
      setDone(`Cobrança de ${euros(refunded.amount)} reembolsada em ${dayAndTime(refunded.refundedAt)}.`)
      setChargeId('')
    })
  }

  return (
    <div className="stack">
      <h2>Reembolsos</h2>
      <p className="muted">
        Reembolsa uma cobrança já paga ao método de pagamento do utilizador. A comissão da PenedoMove sobre essa cobrança
        deixa de contar nas receitas.
      </p>
      <div className="panel form">
        <label className="field">
          <span>Identificador da cobrança</span>
          <input value={chargeId} autoComplete="off" spellCheck={false} onChange={e => {
            setChargeId(e.target.value)
            setDone(null)
          }} />
        </label>
        <Done text={done} />
        {error && <p className="form-error" role="alert">{error}</p>}
        <div className="actions">
          <Confirm label="Reembolsar cobrança" confirm="Sim, reembolsar" disabled={sending || !id}
                   warning="O valor volta ao utilizador e a cobrança fica reembolsada. Não é possível desfazer."
                   onConfirm={refund} />
        </div>
      </div>
    </div>
  )
}
