import { createContext, useContext } from 'react'
import type { Account, Role } from '../api/types'

export interface Auth {
  account: Account | null
  loading: boolean
  login: (email: string, password: string) => Promise<Account>
  logout: () => Promise<void>
}

export const AuthContext= createContext<Auth | null>(null)

export const homeOf: Record<Role, string>= {
  USER: '/',
  CLIENT_MANAGER: '/gestor',
  TECHNICIAN: '/tecnico',
  ADMIN: '/admin',
}

export function useAuth(): Auth {
  const auth= useContext(AuthContext)
  if (!auth) {
    throw new Error('useAuth needs an AuthProvider')
  }
  return auth
}
