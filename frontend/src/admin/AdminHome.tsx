import { useEffect, useState } from 'react'
import { Link, NavLink, Navigate, Route, Routes, useLocation, useNavigate } from 'react-router'
import { api } from '../api/client'
import type { Account, TicketView, ZoneAlertView } from '../api/types'
import { useAuth } from '../auth/session'
import { Accounts } from './Accounts'
import { ClientDetail } from './ClientDetail'
import { Clients } from './Clients'
import { Fleet } from './Fleet'
import { Refunds } from './Refunds'
import { Tickets } from './Tickets'
import { VehicleDetail } from './VehicleDetail'
import { Zones } from './Zones'

export function AdminRoutes({ me }: { me: Account }) {
  return (
    <Routes>
      <Route index element={<Clients />} />
      <Route path="clientes/:id" element={<ClientDetail />} />
      <Route path="frota" element={<Fleet />} />
      <Route path="frota/:code" element={<VehicleDetail />} />
      <Route path="contas" element={<Accounts me={me} />} />
      <Route path="reembolsos" element={<Refunds />} />
      <Route path="tickets" element={<Tickets />} />
      <Route path="zonas" element={<Zones />} />
      <Route path="*" element={<Navigate to="/admin" replace />} />
    </Routes>
  )
}

function Tab({ to, label, waiting, words }: { to: string; label: string; waiting: number; words: [string, string] }) {
  return (
    <NavLink to={to} aria-label={waiting > 0 ? `${label}, ${waiting} ${waiting === 1 ? words[0] : words[1]}` : undefined}>
      {label}{waiting > 0 && <span className="count num" aria-hidden="true">{waiting}</span>}
    </NavLink>
  )
}

export function AdminHome() {
  const { account, logout }= useAuth()
  const navigate= useNavigate()
  const location= useLocation()
  const [overdue, setOverdue]= useState(0)
  const [alerts, setAlerts]= useState(0)

  useEffect(() => {
    api.get<TicketView[]>('/api/admin/tickets?urgency=OVERDUE').then(list => setOverdue(list.length)).catch(() => setOverdue(0))
    api.get<ZoneAlertView[]>('/api/admin/zone-alerts?status=OPEN').then(list => setAlerts(list.length)).catch(() => setAlerts(0))
  }, [location.pathname])

  async function leave() {
    await logout()
    navigate('/entrar', { replace: true })
  }

  if (!account) {
    return null
  }
  const onClients= location.pathname === '/admin' || location.pathname.startsWith('/admin/clientes')

  return (
    <div className="manager">
      <header className="manager-head">
        <div className="manager-title">
          <h1>PenedoMove</h1>
          <p className="muted">{account.name}, administração</p>
        </div>
        <button className="button" type="button" onClick={leave}>Terminar sessão</button>
        <nav className="manager-nav" aria-label="Secções">
          <Link to="/admin" aria-current={onClients ? 'page' : undefined}>Clientes</Link>
          <NavLink to="/admin/frota">Frota</NavLink>
          <NavLink to="/admin/contas">Contas</NavLink>
          <NavLink to="/admin/reembolsos">Reembolsos</NavLink>
          <Tab to="/admin/tickets" label="Tickets" waiting={overdue} words={['atrasado', 'atrasados']} />
          <Tab to="/admin/zonas" label="Zonas" waiting={alerts} words={['alerta aberto', 'alertas abertos']} />
        </nav>
      </header>
      <main className="manager-main">
        <AdminRoutes me={account} />
      </main>
    </div>
  )
}
