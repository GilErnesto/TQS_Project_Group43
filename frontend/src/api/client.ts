import { inPortuguese } from './messages'

export class ApiError extends Error {
  readonly status: number

  constructor(status: number, message: string) {
    super(message)
    this.status= status
  }
}

const FALLBACK= 'O servidor não respondeu como esperado. Tente outra vez.'

function csrfCookie(): string | null {
  const entry= document.cookie.split('; ').find(part => part.startsWith('XSRF-TOKEN='))
  return entry ? decodeURIComponent(entry.slice('XSRF-TOKEN='.length)) : null
}

async function ensureCsrfCookie(): Promise<string | null> {
  if (!csrfCookie()) {
    await fetch('/api/clients', { credentials: 'same-origin' })
  }
  return csrfCookie()
}

async function request<T>(method: string, path: string, body?: unknown): Promise<T> {
  const headers: Record<string, string>= { Accept: 'application/json' }
  if (method !== 'GET') {
    const token= await ensureCsrfCookie()
    if (token) {
      headers['X-XSRF-TOKEN']= token
    }
  }
  if (body !== undefined) {
    headers['Content-Type']= 'application/json'
  }
  const response= await fetch(path, {
    method,
    headers,
    credentials: 'same-origin',
    body: body === undefined ? undefined : JSON.stringify(body),
  })
  const data= parse(await response.text())
  if (!response.ok) {
    throw new ApiError(response.status, typeof data?.message === 'string' ? inPortuguese(data.message) : FALLBACK)
  }
  return data as T
}

function parse(text: string) {
  if (!text) {
    return undefined
  }
  try {
    return JSON.parse(text)
  } catch {
    return undefined
  }
}

export const api= {
  get: <T>(path: string) => request<T>('GET', path),
  post: <T>(path: string, body?: unknown) => request<T>('POST', path, body),
  put: <T>(path: string, body?: unknown) => request<T>('PUT', path, body),
  del: <T>(path: string) => request<T>('DELETE', path),
}

export function messageOf(error: unknown): string {
  return error instanceof ApiError ? error.message : 'Não foi possível ligar ao servidor. Verifique a ligação e tente outra vez.'
}
