import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import { api } from '../api/client'
import type { Account } from '../api/types'
import { AuthContext } from './session'

export function AuthProvider({ children }: { children: ReactNode }) {
  const [account, setAccount]= useState<Account | null>(null)
  const [loading, setLoading]= useState(true)

  useEffect(() => {
    api.get<Account>('/api/auth/me')
      .then(setAccount, () => setAccount(null))
      .finally(() => setLoading(false))
  }, [])

  const login= useCallback(async (email: string, password: string) => {
    const signedIn= await api.post<Account>('/api/auth/login', { email, password })
    setAccount(signedIn)
    return signedIn
  }, [])

  const logout= useCallback(async () => {
    await api.post('/api/auth/logout').catch(() => undefined)
    setAccount(null)
  }, [])

  const value= useMemo(() => ({ account, loading, login, logout }), [account, loading, login, logout])
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
