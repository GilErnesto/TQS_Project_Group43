import { useEffect } from 'react'

export const LIVE_EVERY_MS= 5_000

export function usePolling(refresh: () => void, everyMs: number | null= LIVE_EVERY_MS) {
  useEffect(() => {
    if (everyMs === null) {
      return
    }
    const id= window.setInterval(() => {
      if (document.visibilityState !== 'hidden') {
        refresh()
      }
    }, everyMs)
    return () => window.clearInterval(id)
  }, [refresh, everyMs])
}
