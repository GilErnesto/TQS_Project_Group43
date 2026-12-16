import { useState } from 'react'
import { messageOf } from './client'

export function useAction() {
  const [sending, setSending]= useState(false)
  const [error, setError]= useState<string | null>(null)

  async function run<T>(action: () => Promise<T>, done: (result: T) => void) {
    setSending(true)
    setError(null)
    try {
      done(await action())
    } catch (e) {
      setError(messageOf(e))
    } finally {
      setSending(false)
    }
  }

  return { sending, error, run }
}
