import { useState, type FormEvent } from 'react'
import { api } from '../api/client'
import type { AdminHub, RegisteredVehicle, VehicleType } from '../api/types'
import { useAction } from '../api/useAction'
import { vehicleName } from '../user/format'

const CODE= /^[A-Za-z0-9-]{2,20}$/
const TYPES= Object.keys(vehicleName) as VehicleType[]

export function VehicleForm({ clientId, hubs, onDone, onCancel }: {
  clientId: string
  hubs: AdminHub[]
  onDone: (vehicle: RegisteredVehicle) => void
  onCancel: () => void
}) {
  const withRoom= hubs.filter(hub => hub.vehicles < hub.capacity)
  const [code, setCode]= useState('')
  const [type, setType]= useState<VehicleType>('E_BIKE')
  const [model, setModel]= useState('')
  const [hubCode, setHubCode]= useState(withRoom[0]?.code ?? '')
  const [invalid, setInvalid]= useState<string | null>(null)
  const { sending, error, run }= useAction()

  function send(event: FormEvent) {
    event.preventDefault()
    if (!CODE.test(code.trim())) {
      setInvalid('O código tem 2 a 20 letras, algarismos ou hífenes.')
    } else if (!model.trim()) {
      setInvalid('Escreva o modelo.')
    } else {
      setInvalid(null)
      const body= { code: code.trim().toUpperCase(), type, model: model.trim(), clientId, hubCode }
      run(() => api.post<RegisteredVehicle>('/api/admin/vehicles', body), onDone)
    }
  }

  return (
    <form className="form panel" aria-label="Novo veículo" onSubmit={send} noValidate>
      <h3>Novo veículo</h3>
      {withRoom.length === 0 ? (
        <p>Nenhum hub deste cliente tem lugar livre. Aumente a capacidade de um hub ou crie outro.</p>
      ) : (
        <>
          <div className="field">
            <label htmlFor="vehicle-code">Código</label>
            <input id="vehicle-code" value={code} maxLength={20} autoCapitalize="characters" aria-describedby="vehicle-code-hint"
                   onChange={e => setCode(e.target.value)} />
            <small id="vehicle-code-hint">O mesmo que o veículo envia na telemetria, por exemplo EB-051.</small>
          </div>
          <fieldset className="choice">
            <legend>Tipo</legend>
            {TYPES.map(option => (
              <label key={option}>
                <input type="radio" name="vehicle-type" checked={type === option} onChange={() => setType(option)} />
                {vehicleName[option]}
              </label>
            ))}
          </fieldset>
          <label className="field">
            Modelo
            <input value={model} maxLength={100} onChange={e => setModel(e.target.value)} />
          </label>
          <label className="field">
            Hub
            <select value={hubCode} onChange={e => setHubCode(e.target.value)}>
              {withRoom.map(hub => (
                <option key={hub.code} value={hub.code}>
                  {hub.code}, {hub.name} ({hub.capacity - hub.vehicles} livres)
                </option>
              ))}
            </select>
          </label>
        </>
      )}
      {(invalid ?? error) && <p className="form-error" role="alert">{invalid ?? error}</p>}
      <div className="actions">
        {withRoom.length > 0 && <button className="button primary" type="submit" disabled={sending}>Registar</button>}
        <button className="button quiet" type="button" onClick={onCancel}>Cancelar</button>
      </div>
    </form>
  )
}
