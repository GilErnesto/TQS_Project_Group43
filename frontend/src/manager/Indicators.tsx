import { useEffect, useId, useState } from 'react'
import { api, messageOf } from '../api/client'
import type { HubSla, KpiPeriod, SlaReport, UsageKpis } from '../api/types'
import { vehicleName } from '../user/format'
import { dayName, minutesText, percent, percentOf, periodText, target, todayInLisbon } from './labels'

type Load= { state: 'loading' } | { state: 'error'; message: string } | { state: 'ready'; usage: UsageKpis; sla: SlaReport | null }
type Result= Exclude<Load, { state: 'loading' }> & { key: string }

const PERIODS: [KpiPeriod, string][]= [['DAY', 'Dia'], ['WEEK', 'Semana'], ['MONTH', 'Mês']]

function BelowTarget({ below }: { below: boolean }) {
  return below ? <span className="below">Abaixo da meta</span> : null
}

export function Indicators({ today= todayInLisbon() }: { today?: string }) {
  const [period, setPeriod]= useState<KpiPeriod>('WEEK')
  const [date, setDate]= useState(today)
  const [attempt, setAttempt]= useState(0)
  const [result, setResult]= useState<Result | null>(null)
  const name= useId()
  const dateId= useId()
  const query= `period=${period}&date=${date}`
  const key= `${query}#${attempt}`
  const load: Load= result && result.key === key ? result : { state: 'loading' }

  useEffect(() => {
    let current= true
    Promise.all([
      api.get<UsageKpis>(`/api/client/kpis?${query}`),
      period === 'MONTH' ? Promise.resolve(null) : api.get<SlaReport>(`/api/client/sla?${query}`),
    ])
      .then(([usage, sla]) => current && setResult({ state: 'ready', usage, sla, key }))
      .catch(e => current && setResult({ state: 'error', message: messageOf(e), key }))
    return () => {
      current= false
    }
  }, [query, period, key])

  return (
    <div className="indicators">
      <div className="period-bar">
        <fieldset className="choice">
          <legend className="visually-hidden">Período</legend>
          {PERIODS.map(([value, label]) => (
            <label key={value}>
              <input type="radio" name={name} checked={period === value} onChange={() => setPeriod(value)} />
              <span>{label}</span>
            </label>
          ))}
        </fieldset>
        <div className="field date-field">
          <label htmlFor={dateId}>Data</label>
          <input id={dateId} type="date" required max={today} value={date}
                 onChange={e => e.target.value && setDate(e.target.value)} />
        </div>
        <div className="actions export">
          <a className="button" href={`/api/client/kpis/export?${query}&format=CSV`} download>Exportar CSV</a>
          <a className="button primary" href={`/api/client/kpis/export?${query}&format=PDF`} download>Exportar PDF</a>
        </div>
      </div>
      {load.state === 'loading' && <p className="muted" role="status">A calcular os indicadores…</p>}
      {load.state === 'error' && (
        <div className="form">
          <p className="form-error" role="alert">{load.message}</p>
          <div className="actions">
            <button className="button" type="button" onClick={() => setAttempt(n => n + 1)}>Tentar outra vez</button>
          </div>
        </div>
      )}
      {load.state === 'ready' && <Report usage={load.usage} sla={load.sla} />}
    </div>
  )
}

function Report({ usage, sla }: { usage: UsageKpis; sla: SlaReport | null }) {
  const availability= new Map((sla?.hubs ?? []).map(hub => [hub.hubCode, hub]))
  const withDays= (sla?.hubs ?? []).filter(hub => hub.days.length > 1)

  return (
    <>
      <div className="report-head">
        <h2>{periodText(usage.period, usage.from, usage.to)}</h2>
        <p className="lead">
          <strong className="num">{usage.total.trips}</strong> {usage.total.trips === 1 ? 'viagem' : 'viagens'},{' '}
          <strong className="num">{minutesText(usage.total.minutesInUse)} em uso</strong>,{' '}
          <strong className="num">{percentOf(usage.total.utilizationRate)}</strong> de utilização da frota.
        </p>
      </div>

      <section className="report-block" aria-labelledby="by-hub">
        <h3 id="by-hub">Por hub</h3>
        {usage.byHub.length === 0
          ? <p className="muted">A organização ainda não tem hubs.</p>
          : (
            <table className="kpi-table">
              <thead>
                <tr>
                  <th scope="col">Hub</th>
                  <th scope="col">Viagens</th>
                  <th scope="col">Tempo em uso</th>
                  <th scope="col">Utilização</th>
                  {sla && <th scope="col">Disponibilidade (meta {target(sla.targets.availabilityPct)})</th>}
                </tr>
              </thead>
              <tbody>
                {usage.byHub.map(hub => {
                  const sla_= availability.get(hub.hubCode)
                  return (
                    <tr key={hub.hubCode} className={sla_?.belowTarget ? 'is-below' : undefined}>
                      <th scope="row"><span className="num">{hub.hubCode}</span> <span className="muted">{hub.hubName}</span></th>
                      <td data-label="Viagens" className="num">{hub.trips}</td>
                      <td data-label="Tempo em uso" className="num">{minutesText(hub.minutesInUse)}</td>
                      <td data-label="Utilização" className="num">{percentOf(hub.utilizationRate)}</td>
                      {sla && (
                        <td data-label="Disponibilidade">
                          <span className="num">{percent(sla_?.availabilityPct ?? null)}</span> <BelowTarget below={!!sla_?.belowTarget} />
                        </td>
                      )}
                    </tr>
                  )
                })}
              </tbody>
            </table>
          )}
        {withDays.map(hub => <Days key={hub.hubCode} hub={hub} />)}
      </section>

      <section className="report-block" aria-labelledby="by-type">
        <h3 id="by-type">Por tipo de veículo</h3>
        <table className="kpi-table">
          <thead>
            <tr>
              <th scope="col">Tipo</th>
              <th scope="col">Viagens</th>
              <th scope="col">Tempo em uso</th>
              <th scope="col">Utilização</th>
            </tr>
          </thead>
          <tbody>
            {usage.byVehicleType.map(type => (
              <tr key={type.vehicleType}>
                <th scope="row">{vehicleName[type.vehicleType]}</th>
                <td data-label="Viagens" className="num">{type.trips}</td>
                <td data-label="Tempo em uso" className="num">{minutesText(type.minutesInUse)}</td>
                <td data-label="Utilização" className="num">{percentOf(type.utilizationRate)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </section>

      <section className="report-block" aria-labelledby="tickets-sla">
        <h3 id="tickets-sla">Tickets de manutenção</h3>
        {sla ? <TicketLine sla={sla} /> : (
          <p className="muted">A disponibilidade e os prazos dos tickets contam-se por dia ou por semana.</p>
        )}
      </section>
    </>
  )
}

function TicketLine({ sla }: { sla: SlaReport }) {
  const { due, withinSla, withinSlaPct, belowTarget }= sla.tickets
  if (due === 0) {
    return <p>Nenhum ticket tinha o prazo neste período.</p>
  }
  return (
    <p>
      <span>{`${withinSla} de ${due} tickets fechados dentro do prazo (${percent(withinSlaPct)}). Meta: ${target(sla.targets.ticketsWithinSlaPct)}.`}</span>
      {' '}<BelowTarget below={belowTarget} />
    </p>
  )
}

function Days({ hub }: { hub: HubSla }) {
  return (
    <details className="days">
      <summary>Disponibilidade por dia, {hub.hubCode}</summary>
      <ul>
        {hub.days.map(day => (
          <li key={day.date}>
            <span>{dayName(day.date)}</span>
            <span className="num">{percent(day.availabilityPct)}</span>
            <BelowTarget below={day.belowTarget} />
          </li>
        ))}
      </ul>
    </details>
  )
}
