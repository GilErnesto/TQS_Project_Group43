import { useState, type FormEvent } from 'react'
import type { AdminHub, HubTerms } from '../api/types'
import { useAction } from '../api/useAction'
import type { Point } from '../map/motion'
import { decimal } from './labels'
import { PickMap } from './PickMap'
import { VILA_POUCA } from './zoneDrawing'

const CODE= /^[A-Za-z0-9-]{2,20}$/

function written(value: number | undefined): string {
  return value === undefined ? '' : String(value).replace('.', ',')
}

export function HubForm({ hub, around, onSave, onCancel }: {
  hub?: AdminHub
  around?: Point
  onSave: (code: string, terms: HubTerms) => Promise<unknown>
  onCancel: () => void
}) {
  const [code, setCode]= useState(hub?.code ?? '')
  const [name, setName]= useState(hub?.name ?? '')
  const [lat, setLat]= useState(written(hub?.location.lat))
  const [lon, setLon]= useState(written(hub?.location.lon))
  const [capacity, setCapacity]= useState(hub ? String(hub.capacity) : '')
  const [invalid, setInvalid]= useState<string | null>(null)
  const { sending, error, run }= useAction()
  const title= hub ? `Editar ${hub.code}` : 'Novo hub'
  const typed= { lat: decimal(lat), lon: decimal(lon) }
  const point= lat && lon && Number.isFinite(typed.lat) && Number.isFinite(typed.lon) ? typed : null

  function pick(picked: Point) {
    setLat(written(picked.lat))
    setLon(written(picked.lon))
  }

  function send(event: FormEvent) {
    event.preventDefault()
    const seats= Number(capacity)
    if (!hub && !CODE.test(code.trim())) {
      setInvalid('O código tem 2 a 20 letras, algarismos ou hífenes.')
    } else if (!name.trim()) {
      setInvalid('Escreva o nome do hub.')
    } else if (!point || Math.abs(point.lat) > 90 || Math.abs(point.lon) > 180) {
      setInvalid('Toque no mapa ou escreva a latitude e a longitude.')
    } else if (!Number.isInteger(seats) || seats < 1) {
      setInvalid('A capacidade é um número inteiro, pelo menos 1.')
    } else {
      setInvalid(null)
      run(() => onSave(code.trim().toUpperCase(), { name: name.trim(), location: point, capacity: seats }), () => undefined)
    }
  }

  return (
    <form className="form panel" aria-label={title} onSubmit={send} noValidate>
      <h3>{title}</h3>
      {!hub && (
        <div className="field">
          <label htmlFor="hub-code">Código</label>
          <input id="hub-code" value={code} maxLength={20} autoCapitalize="characters" aria-describedby="hub-code-hint"
                 onChange={e => setCode(e.target.value)} />
          <small id="hub-code-hint">Fica para sempre. Aparece nas leituras dos veículos.</small>
        </div>
      )}
      <label className="field">
        Nome
        <input value={name} maxLength={100} onChange={e => setName(e.target.value)} />
      </label>
      <p className="hint">Toque no mapa no sítio do hub, ou escreva as coordenadas.</p>
      <PickMap point={point} around={around ?? VILA_POUCA} onPick={pick} />
      <div className="field-row">
        <label className="field">
          Latitude
          <input inputMode="decimal" value={lat} onChange={e => setLat(e.target.value)} />
        </label>
        <label className="field">
          Longitude
          <input inputMode="decimal" value={lon} onChange={e => setLon(e.target.value)} />
        </label>
        <label className="field">
          Capacidade
          <input inputMode="numeric" value={capacity} onChange={e => setCapacity(e.target.value)} />
        </label>
      </div>
      {(invalid ?? error) && <p className="form-error" role="alert">{invalid ?? error}</p>}
      <div className="actions">
        <button className="button primary" type="submit" disabled={sending}>{hub ? 'Guardar hub' : 'Criar hub'}</button>
        <button className="button quiet" type="button" onClick={onCancel}>Cancelar</button>
      </div>
    </form>
  )
}
