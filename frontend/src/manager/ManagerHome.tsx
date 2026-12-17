import { useCallback, useEffect, useState } from 'react'
import { NavLink, Navigate, Route, Routes, useNavigate } from 'react-router'
import { api } from '../api/client'
import type { Client, ResidentRequestView } from '../api/types'
import { useAuth } from '../auth/session'
import { Fleet } from './Fleet'
import { Indicators } from './Indicators'
import { Residents } from './Residents'
import { Revenue } from './Revenue'
import { Rules } from './Rules'
import { Tickets } from './Tickets'
import { Users } from './Users'

export function ManagerHome() {
  const { account, logout }= useAuth()
  const navigate= useNavigate()
  const [organisation, setOrganisation]= useState<string | null>(null)
  const [pending, setPending]= useState(0)

  useEffect(() => {
    api.get<Client[]>('/api/clients')
      .then(clients => setOrganisation(clients.find(client => client.id === account?.clientId)?.name ?? null))
      .catch(() => setOrganisation(null))
  }, [account?.clientId])

  const countPending= useCallback(() => {
    api.get<ResidentRequestView[]>('/api/client/resident-requests')
      .then(requests => setPending(requests.filter(request => request.status === 'PENDING').length))
      .catch(() => setPending(0))
  }, [])

  useEffect(countPending, [countPending])

  async function leave() {
    await logout()
    navigate('/entrar', { replace: true })
  }

  return (
    <div className="manager">
      <header className="manager-head">
        <div className="manager-title">
          <h1>{organisation ?? 'A sua organização'}</h1>
          <p className="muted">{account?.name}, gestão de cliente</p>
        </div>
        <button className="button" type="button" onClick={leave}>Terminar sessão</button>
        <nav className="manager-nav" aria-label="Secções">
          <NavLink to="/gestor" end>Indicadores</NavLink>
          <NavLink to="/gestor/frota">Frota</NavLink>
          <NavLink to="/gestor/tickets">Tickets</NavLink>
          <NavLink to="/gestor/receitas">Receitas</NavLink>
          <NavLink to="/gestor/regras">Regras</NavLink>
          <NavLink to="/gestor/residentes" aria-label={pending > 0 ? `Residentes, ${pending} à espera` : undefined}>
            Residentes{pending > 0 && <span className="count num" aria-hidden="true">{pending}</span>}
          </NavLink>
          <NavLink to="/gestor/utilizadores">Utilizadores</NavLink>
        </nav>
      </header>
      <main className="manager-main">
        <Routes>
          <Route index element={<Indicators />} />
          <Route path="frota" element={<Fleet />} />
          <Route path="tickets" element={<Tickets />} />
          <Route path="receitas" element={<Revenue />} />
          <Route path="regras" element={<Rules />} />
          <Route path="residentes" element={<Residents onDecided={countPending} />} />
          <Route path="utilizadores" element={<Users />} />
          <Route path="*" element={<Navigate to="/gestor" replace />} />
        </Routes>
      </main>
    </div>
  )
}
