import type { ReactNode } from 'react'
import { Navigate } from 'react-router'
import type { Role } from '../api/types'
import { homeOf, useAuth } from './session'

export function RequireRole({ role, children }: { role: Role; children: ReactNode }) {
  const { account, loading }= useAuth()
  if (loading) {
    return <p className="page-status" role="status">A abrir a sua sessão…</p>
  }
  if (!account) {
    return <Navigate to="/entrar" replace />
  }
  if (account.role !== role) {
    return <Navigate to={homeOf[account.role]} replace />
  }
  return children
}
