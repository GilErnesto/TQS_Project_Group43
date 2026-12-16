import { vi } from 'vitest'

export interface Call {
  method: string
  path: string
  headers: Record<string, string>
  body: unknown
}

type Reply= { status?: number; body?: unknown }
type Route= (call: Call) => Reply | undefined

export function fakeServer(routes: Record<string, Reply | Route>) {
  const calls: Call[]= []
  const fetchMock= vi.fn(async (input: RequestInfo | URL, init: RequestInit= {}) => {
    const method= (init.method ?? 'GET').toUpperCase()
    const path= String(input)
    const headers= Object.fromEntries(new Headers(init.headers).entries())
    const body= typeof init.body === 'string' ? JSON.parse(init.body) : undefined
    const call= { method, path, headers, body }
    calls.push(call)
    const route= routes[`${method} ${path}`] ?? routes[`${method} ${path.split('?')[0]}`]
    const reply= typeof route === 'function' ? route(call) : route
    if (!reply) {
      return new Response(null, { status: 404 })
    }
    const status= reply.status ?? 200
    if (reply.body === undefined) {
      return new Response(null, { status })
    }
    return new Response(JSON.stringify(reply.body), { status, headers: { 'Content-Type': 'application/json' } })
  })
  vi.stubGlobal('fetch', fetchMock)
  return { calls }
}
