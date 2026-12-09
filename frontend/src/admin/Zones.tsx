import { useState, type FormEvent } from 'react'
import { api, messageOf } from '../api/client'
import type { ClientDetails, Zone, ZoneAlertView } from '../api/types'
import { useAction } from '../api/useAction'
import type { Point } from '../map/motion'
import { dayAndTime } from '../user/format'
import { count } from './labels'
import { Confirm, Done, Loading } from './parts'
import { useResource } from './useResource'
import { pointsOf, ringOf, textOf } from './zoneDrawing'
import { ZoneMap } from './ZoneMap'

function NewZone({ clients, points, onPoints, onDone, onCancel }: {
  clients: ClientDetails[]
  points: Point[]
  onPoints: (points: Point[]) => void
  onDone: (zone: Zone) => void
  onCancel: () => void
}) {
  const [clientId, setClientId]= useState(clients[0]?.id ?? '')
  const [name, setName]= useState('')
  const [typed, setTyped]= useState<string | null>(null)
  const [invalid, setInvalid]= useState<string | null>(null)
  const { sending, error, run }= useAction()

  function send(event: FormEvent) {
    event.preventDefault()
    if (!clientId) {
      setInvalid('Escolha o cliente da zona.')
    } else if (!name.trim()) {
      setInvalid('Escreva o nome da zona.')
    } else if (points.length < 3) {
      setInvalid('Marque pelo menos três pontos.')
    } else {
      setInvalid(null)
      const body= { clientId, name: name.trim(), area: { type: 'Polygon', coordinates: [ringOf(points)] } }
      run(() => api.post<Zone>('/api/admin/zones', body), onDone)
    }
  }

  return (
    <form className="form panel" aria-label="Nova zona" onSubmit={send} noValidate>
      <h3>Nova zona</h3>
      <p className="hint">Toque no mapa para marcar os cantos da zona, pela ordem. Os veículos em viagem devem ficar dentro dela.</p>
      <label className="field">
        Cliente
        <select value={clientId} onChange={e => setClientId(e.target.value)}>
          {clients.map(client => <option key={client.id} value={client.id}>{client.name}</option>)}
        </select>
      </label>
      <label className="field">
        Nome
        <input value={name} maxLength={100} onChange={e => setName(e.target.value)} />
      </label>
      <div className="row-line">
        <span className="num" aria-live="polite">{count(points.length, 'ponto marcado', 'pontos marcados')}</span>
        <div className="actions">
          <button className="button quiet" type="button" disabled={points.length === 0}
                  onClick={() => { setTyped(null); onPoints(points.slice(0, -1)) }}>
            Desfazer último ponto
          </button>
          <button className="button quiet" type="button" disabled={points.length === 0}
                  onClick={() => { setTyped(null); onPoints([]) }}>
            Limpar
          </button>
        </div>
      </div>
      <details className="days">
        <summary>Escrever as coordenadas</summary>
        <label className="field">
          Pontos, um por linha: latitude, longitude
          <textarea rows={5} value={typed ?? textOf(points)} onChange={e => {
            setTyped(e.target.value)
            onPoints(pointsOf(e.target.value))
          }} />
        </label>
      </details>
      {(invalid ?? error) && <p className="form-error" role="alert">{invalid ?? error}</p>}
      <div className="actions">
        <button className="button primary" type="submit" disabled={sending}>Criar zona</button>
        <button className="button quiet" type="button" onClick={onCancel}>Cancelar</button>
      </div>
    </form>
  )
}

function Alerts({ status, alerts, onClosed }: { status: 'OPEN' | 'CLOSED'; alerts: ZoneAlertView[]; onClosed: (alert: ZoneAlertView) => void }) {
  const { sending, error, run }= useAction()
  if (alerts.length === 0) {
    return <p>{status === 'OPEN' ? 'Nenhum veículo está fora da sua zona.' : 'Ainda não há alertas fechados.'}</p>
  }
  return (
    <>
      {error && <p className="form-error" role="alert">{error}</p>}
      <ul className="rows">
        {alerts.map(alert => (
          <li key={alert.id} aria-label={alert.vehicleCode}>
            <div className="row-main">
              <span className="num">{alert.vehicleCode}</span>
              <span className="muted num">{dayAndTime(alert.raisedAt)}</span>
            </div>
            <span className={alert.status === 'OPEN' ? 'below' : undefined}>Saiu de {alert.zoneName}</span>
            <span className="muted">{alert.userName}, {alert.userEmail}</span>
            {alert.status === 'OPEN' ? (
              <div className="actions">
                <button className="button" type="button" disabled={sending}
                        onClick={() => run(() => api.post<ZoneAlertView>(`/api/admin/zone-alerts/${alert.id}/close`), onClosed)}>
                  Fechar alerta
                </button>
              </div>
            ) : (
              <span className="muted">
                {alert.closeReason === 'RETURNED' ? 'Voltou à zona' : `Fechado por ${alert.closedBy}`}
                {alert.closedAt && `, ${dayAndTime(alert.closedAt)}`}
              </span>
            )}
          </li>
        ))}
      </ul>
    </>
  )
}

export function Zones() {
  const zones= useResource<Zone[]>('/api/admin/zones')
  const clients= useResource<ClientDetails[]>('/api/admin/clients')
  const [status, setStatus]= useState<'OPEN' | 'CLOSED'>('OPEN')
  const alerts= useResource<ZoneAlertView[]>(`/api/admin/zone-alerts?status=${status}`)
  const [drawing, setDrawing]= useState(false)
  const [points, setPoints]= useState<Point[]>([])
  const [done, setDone]= useState<string | null>(null)
  const [error, setError]= useState<string | null>(null)
  const zoneList= zones.resource.state === 'ready' ? zones.resource.data : []
  const clientList= clients.resource.state === 'ready' ? clients.resource.data : []
  const alertList= alerts.resource.state === 'ready' ? alerts.resource.data : []

  async function remove(zone: Zone) {
    setError(null)
    try {
      await api.del(`/api/admin/zones/${zone.id}`)
      setDone(`Zona ${zone.name} removida.`)
      zones.reload()
    } catch (e) {
      setError(messageOf(e))
    }
  }

  return (
    <div className="zones">
      <ZoneMap zones={zoneList} alerts={status === 'OPEN' ? alertList : []} draft={drawing ? points : []}
               onPick={drawing ? point => setPoints([...points, point]) : null} />
      <div className="stack">
        <div className="page-bar">
          <h2>Zonas</h2>
          {!drawing && <button className="button primary" type="button" onClick={() => { setDone(null); setPoints([]); setDrawing(true) }}>Nova zona</button>}
        </div>
        <p className="muted">A linha vermelha marca a área onde os veículos em viagem podem andar. Sair dela abre um alerta.</p>
        <Done text={done} />
        {drawing && (
          <NewZone clients={clientList} points={points} onPoints={setPoints} onCancel={() => setDrawing(false)}
                   onDone={zone => {
                     setDrawing(false)
                     setDone(`Zona ${zone.name} criada.`)
                     zones.reload()
                   }} />
        )}
        <section className="panel stack" aria-labelledby="alerts-title">
          <h3 id="alerts-title">Alertas de saída</h3>
          <fieldset className="choice">
            <legend className="visually-hidden">Alertas a mostrar</legend>
            <label><input type="radio" name="alert-status" checked={status === 'OPEN'} onChange={() => setStatus('OPEN')} />Abertos</label>
            <label><input type="radio" name="alert-status" checked={status === 'CLOSED'} onChange={() => setStatus('CLOSED')} />Fechados</label>
          </fieldset>
          <Loading resource={alerts.resource} what="os alertas" onRetry={alerts.reload}>
            <Alerts status={status} alerts={alertList} onClosed={alert => {
              setDone(`Alerta de ${alert.vehicleCode} fechado. Só abre outro se o veículo voltar à zona e sair de novo.`)
              alerts.reload()
            }} />
          </Loading>
        </section>
        <section className="panel stack" aria-labelledby="zones-title">
          <h3 id="zones-title">Zonas ativas</h3>
          {error && <p className="form-error" role="alert">{error}</p>}
          <Loading resource={zones.resource} what="as zonas" onRetry={zones.reload}>
            {zoneList.length === 0 ? <p>Ainda não há zonas. Sem zona, os veículos desse cliente não são vigiados.</p> : (
              <ul className="rows">
                {zoneList.map(zone => (
                  <li key={zone.id} aria-label={zone.name}>
                    <div className="row-main">
                      <span>{zone.name}</span>
                      <span className="muted">{clientList.find(client => client.id === zone.clientId)?.name}</span>
                    </div>
                    <div className="actions">
                      <Confirm label="Remover" confirm={`Sim, remover ${zone.name}`}
                               warning="Os veículos deste cliente deixam de ser vigiados nesta zona."
                               onConfirm={() => remove(zone)} />
                    </div>
                  </li>
                ))}
              </ul>
            )}
          </Loading>
        </section>
      </div>
    </div>
  )
}
