import { useCallback, useEffect, useState } from 'react'
import { api, messageOf } from '../api/client'

export type Resource<T>= { state: 'loading' } | { state: 'error'; message: string } | { state: 'ready'; data: T }

export function useResource<T>(path: string) {
  const [result, setResult]= useState<{ path: string; value: Resource<T> } | null>(null)
  const [version, setVersion]= useState(0)

  useEffect(() => {
    let live= true
    api.get<T>(path)
      .then(data => live && setResult({ path, value: { state: 'ready', data } }))
      .catch(e => live && setResult({ path, value: { state: 'error', message: messageOf(e) } }))
    return () => {
      live= false
    }
  }, [path, version])

  const reload= useCallback(() => setVersion(v => v + 1), [])
  const value: Resource<T>= result && result.path === path ? result.value : { state: 'loading' }
  return { resource: value, reload }
}
