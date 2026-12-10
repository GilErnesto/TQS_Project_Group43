import { useCallback, useEffect, useState } from 'react'
import { useNavigate } from 'react-router'
import { api, messageOf } from '../api/client'
import type { FaultAlert, VehicleToRepair } from '../api/types'
import { useAuth } from '../auth/session'
import { Inbox } from './Inbox'
import { ManualTicketForm } from './ManualTicketForm'
import { RepairMap } from './RepairMap'
import { VehicleDetail } from './VehicleDetail'

type Load= { state: 'loading' } | { state: 'error'; message: string } | { state: 'ready'; vehicles: VehicleToRepair[] }

export function TechnicianHome() {
  const { account, logout }= useAuth()
  const navigate= useNavigate()
  const [load, setLoad]= useState<Load>({ state: 'loading' })
  const [alerts, setAlerts]= useState<FaultAlert[]>([])
  const [selected, setSelected]= useState<VehicleToRepair | null>(null)
  const [manual, setManual]= useState(false)
  const [notice, setNotice]= useState<string | null>(null)

  const refresh= useCallback(() => {
    api.get<VehicleToRepair[]>('/api/technician/vehicles/map')
      .then(vehicles => {
        setLoad({ state: 'ready', vehicles })
        setSelected(current => current && (vehicles.find(vehicle => vehicle.code === current.code) ?? current))
      })
      .catch(e => setLoad(current => current.state === 'ready' ? current : { state: 'error', message: messageOf(e) }))
    api.get<FaultAlert[]>('/api/technician/alerts').then(setAlerts).catch(() => setAlerts([]))
  }, [])

  useEffect(() => {
    refresh()
    const timer= setInterval(refresh, 30_000)
    return () => clearInterval(timer)
  }, [refresh])

  const vehicles= load.state === 'ready' ? load.vehicles : []
  const withoutTicket= vehicles.filter(vehicle => !vehicle.ticket).length
  const opened= vehicles.length - withoutTicket

  function select(code: string) {
    setSelected(vehicles.find(vehicle => vehicle.code === code) ?? null)
    setManual(false)
    setNotice(null)
  }

  function retry() {
    setLoad({ state: 'loading' })
    refresh()
  }

  function ticketOpened(code: string) {
    setManual(false)
    setNotice(`Ticket aberto para o veículo ${code}.`)
    refresh()
  }

  async function leave() {
    await logout()
    navigate('/entrar', { replace: true })
  }

  const alertOf= (code: string) => alerts.find(alert => alert.vehicleId === code && alert.status === 'OPEN') ?? null

  return (
    <main className="map-area">
      <h1 className="visually-hidden">Manutenção</h1>
      <RepairMap vehicles={vehicles} selected={selected?.code ?? null} onSelect={select} />
      <div className="top-bar">
        <button className="button" type="button" onClick={refresh}>Atualizar</button>
        <button className="button" type="button" onClick={leave}>Terminar sessão</button>
      </div>
      <div className="sheet">
        {selected && account && (
          <VehicleDetail key={selected.code} vehicle={selected} alert={alertOf(selected.code)} me={account.id}
                         onChanged={refresh} onClose={() => setSelected(null)} />
        )}
        {!selected && manual && <ManualTicketForm onOpened={ticketOpened} onCancel={() => setManual(false)} />}
        {!selected && !manual && (
          <>
            {notice && <p className="notice" role="status">{notice}</p>}
            {load.state === 'loading' && <p className="muted" role="status">A carregar os veículos avariados…</p>}
            {load.state === 'error' && (
              <div className="form">
                <p className="form-error" role="alert">{load.message}</p>
                <div className="actions"><button className="button" type="button" onClick={retry}>Tentar outra vez</button></div>
              </div>
            )}
            {load.state === 'ready' && (
              <>
                <p className="counts">
                  <span><strong className="num">{withoutTicket}</strong> {withoutTicket === 1 ? 'avaria sem ticket' : 'avarias sem ticket'}</span>
                  <span><strong className="num">{opened}</strong> {opened === 1 ? 'ticket aberto' : 'tickets abertos'}</span>
                </p>
                <Inbox vehicles={vehicles} selected={null} me={account?.id ?? ''} onSelect={select} />
              </>
            )}
            <button className="button block" type="button" onClick={() => setManual(true)}>Abrir ticket para outro veículo</button>
          </>
        )}
      </div>
    </main>
  )
}
