import { useEffect, useState, type FormEvent } from 'react'
import { api, messageOf } from '../api/client'
import type { ClientRules, RateProfile, VehicleType } from '../api/types'
import { useAction } from '../api/useAction'
import { dayAndTime, vehicleName } from '../user/format'

type Load= { state: 'loading' } | { state: 'error'; message: string } | { state: 'ready'; rules: ClientRules }
type Result= Exclude<Load, { state: 'loading' }>

interface Choice {
  allowed: boolean
  price: string
}

const TYPES: VehicleType[]= ['E_BIKE', 'E_SCOOTER']
const PROFILES: RateProfile[]= ['RESIDENT', 'TOURIST']
const PROFILE_NAME: Record<RateProfile, string>= { RESIDENT: 'Residente', TOURIST: 'Turista' }

const keyOf= (type: VehicleType, profile: RateProfile) => `${type}|${profile}`

function initialChoices(rules: ClientRules): Record<string, Choice> {
  const choices: Record<string, Choice>= {}
  for (const type of TYPES) {
    for (const profile of PROFILES) {
      const rate= rules.rates.find(r => r.vehicleType === type && r.userProfile === profile)
      choices[keyOf(type, profile)]= { allowed: rate !== undefined, price: rate ? String(rate.pricePerMinute) : '' }
    }
  }
  return choices
}

const amount= (value: string) => value.trim() === '' ? null : Number(value)

function RulesForm({ rules, onSaved }: { rules: ClientRules; onSaved: (rules: ClientRules) => void }) {
  const [duration, setDuration]= useState(String(rules.maxDurationMinutes))
  const [overtime, setOvertime]= useState(String(rules.overtimeRatePerMinute))
  const [noShow, setNoShow]= useState(String(rules.noShowFee))
  const [choices, setChoices]= useState(() => initialChoices(rules))
  const { sending, error, run }= useAction()

  function change(key: string, patch: Partial<Choice>) {
    setChoices(current => ({ ...current, [key]: { ...current[key], ...patch } }))
  }

  function submit(event: FormEvent) {
    event.preventDefault()
    const rates= TYPES.flatMap(type => PROFILES.flatMap(profile => {
      const choice= choices[keyOf(type, profile)]
      return choice.allowed ? [{ vehicleType: type, userProfile: profile, pricePerMinute: amount(choice.price) }] : []
    }))
    const body= { maxDurationMinutes: amount(duration), overtimeRatePerMinute: amount(overtime), noShowFee: amount(noShow), rates }
    run(() => api.put<ClientRules>('/api/client/rules', body), onSaved)
  }

  return (
    <form className="form" onSubmit={submit}>
      <label className="field">
        <span>Duração máxima (minutos)</span>
        <input type="number" inputMode="numeric" min="1" max="1440" step="1" required value={duration}
               onChange={e => setDuration(e.target.value)} />
      </label>
      <label className="field">
        <span>Preço por minuto do tempo extra (€)</span>
        <input type="number" inputMode="decimal" min="0" step="0.01" required value={overtime}
               onChange={e => setOvertime(e.target.value)} />
      </label>
      <label className="field">
        <span>Taxa de não comparência (€)</span>
        <input type="number" inputMode="decimal" min="0" step="0.01" required value={noShow}
               onChange={e => setNoShow(e.target.value)} />
      </label>
      <section aria-labelledby="rules-rates">
        <h3 id="rules-rates">Quem pode usar o quê, e a que preço</h3>
        <p className="muted">Um veículo só fica disponível para um perfil quando está marcado e tem preço por minuto.</p>
        <ul className="rows">
          {TYPES.flatMap(type => PROFILES.map(profile => {
            const key= keyOf(type, profile)
            const choice= choices[key]
            const name= `${vehicleName[type]}, ${PROFILE_NAME[profile]}`
            return (
              <li key={key}>
                <label className="check">
                  <input type="checkbox" checked={choice.allowed} onChange={e => change(key, { allowed: e.target.checked })} />
                  <span>{name}</span>
                </label>
                <label className="field">
                  <span>Preço por minuto (€)</span>
                  <input type="number" inputMode="decimal" min="0" step="0.01" value={choice.price} disabled={!choice.allowed}
                         aria-label={`Preço por minuto, ${name}`} onChange={e => change(key, { price: e.target.value })} />
                </label>
              </li>
            )
          }))}
        </ul>
      </section>
      {error && <p className="form-error" role="alert">{error}</p>}
      <div className="actions">
        <button className="button primary" type="submit" disabled={sending}>Guardar regras</button>
      </div>
    </form>
  )
}

export function Rules() {
  const [attempt, setAttempt]= useState(0)
  const [result, setResult]= useState<Result | null>(null)
  const [done, setDone]= useState(false)
  const load: Load= result ?? { state: 'loading' }

  useEffect(() => {
    let current= true
    api.get<ClientRules>('/api/client/rules')
      .then(rules => current && setResult({ state: 'ready', rules }))
      .catch(e => current && setResult({ state: 'error', message: messageOf(e) }))
    return () => {
      current= false
    }
  }, [attempt])

  function retry() {
    setResult(null)
    setAttempt(n => n + 1)
  }

  return (
    <div className="indicators">
      {load.state === 'loading' && <p className="muted" role="status">A carregar as regras…</p>}
      {load.state === 'error' && (
        <div className="form">
          <p className="form-error" role="alert">{load.message}</p>
          <div className="actions">
            <button className="button" type="button" onClick={retry}>Tentar outra vez</button>
          </div>
        </div>
      )}
      {load.state === 'ready' && (
        <>
          <div className="report-head">
            <h2>Regras de utilização</h2>
            <p className="lead">Em vigor desde <span className="num">{dayAndTime(load.rules.validFrom)}</span>.</p>
          </div>
          {done && (
            <p className="notice" role="status">
              Regras guardadas. Aplicam-se às novas reservas e viagens. As que já existem mantêm as regras anteriores.
            </p>
          )}
          <RulesForm key={load.rules.validFrom} rules={load.rules} onSaved={rules => {
            setDone(true)
            setResult({ state: 'ready', rules })
          }} />
        </>
      )}
    </div>
  )
}
