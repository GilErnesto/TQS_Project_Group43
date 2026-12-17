import { useState } from 'react'
import { api } from '../api/client'
import type { AdminCharge, RefundedCharge } from '../api/types'
import { useAction } from '../api/useAction'
import { dayAndTime, euros } from '../user/format'
import { Confirm, Done, Loading } from './parts'
import { useResource } from './useResource'

const KIND: Record<AdminCharge['kind'], string>= { TRIP: 'Viagem', NO_SHOW: 'Taxa de não comparência', DAMAGE: 'Reparação' }

function Row({ charge, onRefunded }: { charge: AdminCharge; onRefunded: (refunded: RefundedCharge) => void }) {
  const { sending, error, run }= useAction()

  return (
    <li aria-label={charge.vehicleCode ?? KIND[charge.kind]}>
      <div className="row-main">
        <span>{KIND[charge.kind]}{charge.vehicleCode && <>, <span className="num">{charge.vehicleCode}</span></>}</span>
        <span className="num">{euros(charge.amount)}</span>
      </div>
      <div className="row-line">
        <span>{charge.userName}</span>
        <span className="muted num">{dayAndTime(charge.paidAt ?? charge.createdAt)}</span>
      </div>
      <span className="muted">{charge.userEmail}{charge.clientName && `, ${charge.clientName}`}</span>
      <div className="row-actions">
        <Confirm label="Reembolsar" confirm="Sim, reembolsar" disabled={sending}
                 warning="O valor volta ao utilizador e a cobrança fica reembolsada. Não é possível desfazer."
                 onConfirm={() => run(() => api.post<RefundedCharge>(`/api/admin/charges/${charge.id}/refund`), onRefunded)} />
      </div>
      {error && <p className="form-error" role="alert">{error}</p>}
    </li>
  )
}

export function Refunds() {
  const [done, setDone]= useState<string | null>(null)
  const { resource, reload }= useResource<AdminCharge[]>('/api/admin/charges?status=PAID')
  const list= resource.state === 'ready' ? resource.data : []

  return (
    <div className="stack">
      <h2>Reembolsos</h2>
      <p className="muted">
        As cobranças pagas mais recentes, no máximo 200. Reembolsar devolve o valor ao método de pagamento do utilizador
        e a comissão da PenedoMove sobre essa cobrança deixa de contar nas receitas.
      </p>
      <Done text={done} />
      <Loading resource={resource} what="as cobranças" onRetry={reload}>
        {list.length === 0 ? <p className="panel">Não há cobranças pagas para reembolsar.</p> : (
          <ul className="rows panel">
            {list.map(charge => (
              <Row key={charge.id} charge={charge} onRefunded={refunded => {
                setDone(`Cobrança de ${euros(refunded.amount)} reembolsada em ${dayAndTime(refunded.refundedAt)}.`)
                reload()
              }} />
            ))}
          </ul>
        )}
      </Loading>
    </div>
  )
}
