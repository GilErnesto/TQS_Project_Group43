import { useEffect, useId, useState } from 'react'
import { api, messageOf } from '../api/client'
import type { ClientRevenue, UnpaidCharge } from '../api/types'
import { currentMonth, dayAndTime, euros, monthName, plural } from '../user/format'
import { target } from './labels'

type Load= { state: 'loading' } | { state: 'error'; message: string } | { state: 'ready'; revenue: ClientRevenue }
type Result= Exclude<Load, { state: 'loading' }> & { key: string }

const KIND: Record<UnpaidCharge['kind'], string>= { TRIP: 'Viagem', NO_SHOW: 'Taxa de não comparência' }
const STATUS: Record<UnpaidCharge['status'], string>= { PENDING: 'À espera de pagamento', UNPAID: 'Não paga' }

export function Revenue({ thisMonth= currentMonth() }: { thisMonth?: string }) {
  const [month, setMonth]= useState(thisMonth)
  const [attempt, setAttempt]= useState(0)
  const [result, setResult]= useState<Result | null>(null)
  const monthId= useId()
  const key= `${month}#${attempt}`
  const load: Load= result && result.key === key ? result : { state: 'loading' }

  useEffect(() => {
    let current= true
    api.get<ClientRevenue>(`/api/client/revenue?month=${month}`)
      .then(revenue => current && setResult({ state: 'ready', revenue, key }))
      .catch(e => current && setResult({ state: 'error', message: messageOf(e), key }))
    return () => {
      current= false
    }
  }, [month, key])

  function choose(value: string) {
    if (/^\d{4}-\d{2}$/.test(value)) {
      setMonth(value)
    }
  }

  return (
    <div className="indicators">
      <div className="period-bar">
        <div className="field date-field">
          <label htmlFor={monthId}>Mês</label>
          <input id={monthId} type="month" required max={thisMonth} value={month} onChange={e => choose(e.target.value)} />
        </div>
      </div>
      {load.state === 'loading' && <p className="muted" role="status">A carregar as receitas…</p>}
      {load.state === 'error' && (
        <div className="form">
          <p className="form-error" role="alert">{load.message}</p>
          <div className="actions">
            <button className="button" type="button" onClick={() => setAttempt(n => n + 1)}>Tentar outra vez</button>
          </div>
        </div>
      )}
      {load.state === 'ready' && <Month revenue={load.revenue} />}
    </div>
  )
}

function Month({ revenue }: { revenue: ClientRevenue }) {
  return (
    <>
      <div className="report-head">
        <h2>Receitas de {monthName(revenue.month)}</h2>
        <p className="lead">
          {plural(revenue.paidCharges, 'pagamento recebido', 'pagamentos recebidos')}. Comissão atual da PenedoMove:{' '}
          <strong className="num">{target(revenue.commissionPct)}</strong>.
        </p>
      </div>

      <section className="report-block" aria-labelledby="revenue-paid">
        <h3 id="revenue-paid">Pago pelos utilizadores</h3>
        <table className="kpi-table">
          <tbody>
            <tr>
              <th scope="row">Total cobrado</th>
              <td className="num">{euros(revenue.totalCharged)}</td>
            </tr>
            <tr>
              <th scope="row">Comissão da PenedoMove</th>
              <td className="num">{euros(revenue.commission)}</td>
            </tr>
            <tr>
              <th scope="row">Valor líquido para a organização</th>
              <td className="num"><strong>{euros(revenue.net)}</strong></td>
            </tr>
          </tbody>
        </table>
      </section>

      <section className="report-block" aria-labelledby="revenue-unpaid">
        <h3 id="revenue-unpaid">Por pagar</h3>
        {revenue.unpaid.length === 0 ? <p className="muted">Nada por pagar neste mês.</p> : (
          <>
            <p>
              {plural(revenue.unpaid.length, 'cobrança', 'cobranças')}, <span className="num">{euros(revenue.unpaidTotal)}</span>.
              {' '}Não contam para o total nem pagam comissão.
            </p>
            <ul className="rows">
              {revenue.unpaid.map(charge => (
                <li key={charge.id}>
                  <div className="row-main">
                    <span>{KIND[charge.kind]}, <span className="num">{charge.vehicleCode}</span></span>
                    <span className="num">{euros(charge.amount)}</span>
                  </div>
                  <div className="row-line">
                    <span className="muted num">{dayAndTime(charge.chargedAt)}</span>
                    <span>{STATUS[charge.status]}</span>
                  </div>
                </li>
              ))}
            </ul>
          </>
        )}
      </section>
    </>
  )
}
