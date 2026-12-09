import { useCallback, useEffect, useState } from 'react'
import { ApiError, api, messageOf } from '../api/client'
import type { ResidentRequestView } from '../api/types'
import { dayAndTime } from '../user/format'

type Load= { state: 'loading' } | { state: 'error'; message: string } | { state: 'ready'; requests: ResidentRequestView[] }

const decision: Record<ResidentRequestView['status'], string>= {
  PENDING: 'À espera',
  APPROVED: 'Aprovado',
  REJECTED: 'Rejeitado',
}

export function Residents({ onDecided }: { onDecided: () => void }) {
  const [load, setLoad]= useState<Load>({ state: 'loading' })
  const [sending, setSending]= useState<string | null>(null)
  const [error, setError]= useState<string | null>(null)

  const fetchAll= useCallback(() => {
    api.get<ResidentRequestView[]>('/api/client/resident-requests')
      .then(requests => setLoad({ state: 'ready', requests }))
      .catch(e => setLoad({ state: 'error', message: messageOf(e) }))
  }, [])

  useEffect(fetchAll, [fetchAll])

  async function decide(request: ResidentRequestView, verb: 'approve' | 'reject') {
    setSending(request.id)
    setError(null)
    try {
      await api.post(`/api/client/resident-requests/${request.id}/${verb}`)
      onDecided()
    } catch (e) {
      setError(e instanceof ApiError && e.status === 409
        ? 'Este pedido já foi decidido. A lista foi atualizada.'
        : messageOf(e))
    } finally {
      setSending(null)
      fetchAll()
    }
  }

  if (load.state === 'loading') {
    return <p className="muted" role="status">A carregar os pedidos…</p>
  }
  if (load.state === 'error') {
    return (
      <div className="form">
        <p className="form-error" role="alert">{load.message}</p>
        <div className="actions"><button className="button" type="button" onClick={fetchAll}>Tentar outra vez</button></div>
      </div>
    )
  }

  const pending= load.requests.filter(request => request.status === 'PENDING')
  const decided= load.requests.filter(request => request.status !== 'PENDING')

  return (
    <div className="residents">
      <p className="muted">Uma pessoa aprovada passa a usar os veículos com as regras de residente desta organização.</p>
      {error && <p className="form-error" role="alert">{error}</p>}
      <section aria-labelledby="pending-title" className="report-block">
        <h2 id="pending-title">À espera de decisão</h2>
        {pending.length === 0 ? <p>Não há pedidos à espera.</p> : (
          <ul className="rows">
            {pending.map(request => (
              <li key={request.id}>
                <div className="row-main"><span>{request.name}</span></div>
                <div className="row-line">
                  <span className="muted">{request.email}</span>
                  <span className="muted">Pedido a <span className="num">{dayAndTime(request.requestedAt)}</span></span>
                </div>
                <div className="actions">
                  <button className="button primary" type="button" disabled={sending !== null}
                          aria-label={`Aprovar ${request.name}`} onClick={() => decide(request, 'approve')}>
                    Aprovar
                  </button>
                  <button className="button" type="button" disabled={sending !== null}
                          aria-label={`Rejeitar ${request.name}`} onClick={() => decide(request, 'reject')}>
                    Rejeitar
                  </button>
                </div>
              </li>
            ))}
          </ul>
        )}
      </section>
      {decided.length > 0 && (
        <section aria-labelledby="decided-title" className="report-block">
          <h2 id="decided-title">Decididos</h2>
          <ul className="rows">
            {decided.map(request => (
              <li key={request.id}>
                <div className="row-main">
                  <span>{request.name}</span>
                  <span className={request.status === 'REJECTED' ? 'muted' : undefined}>{decision[request.status]}</span>
                </div>
                <span className="muted">{request.email}</span>
              </li>
            ))}
          </ul>
        </section>
      )}
    </div>
  )
}
