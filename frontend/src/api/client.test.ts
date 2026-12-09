import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import { fakeServer } from '../test/http'
import { ApiError, api } from './client'

function setCookie(value: string | null) {
  document.cookie= value === null
    ? 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/'
    : `XSRF-TOKEN=${value}; path=/`
}

describe('api client', () => {
  beforeEach(() => setCookie(null))
  afterEach(() => vi.unstubAllGlobals())

  test('writes carry the raw XSRF cookie value in the X-XSRF-TOKEN header', async () => {
    setCookie('abc123')
    const server= fakeServer({ 'POST /api/user/bookings': { status: 201, body: { id: 'b1' } } })

    const booking= await api.post<{ id: string }>('/api/user/bookings', { vehicleCode: 'EB-001' })

    expect(booking.id).toBe('b1')
    expect(server.calls[0].headers['x-xsrf-token']).toBe('abc123')
    expect(server.calls[0].headers['content-type']).toBe('application/json')
    expect(server.calls[0].body).toEqual({ vehicleCode: 'EB-001' })
  })

  test('a write without the cookie first asks the server for one', async () => {
    const server= fakeServer({
      'GET /api/clients': () => {
        setCookie('fresh')
        return { body: [] }
      },
      'POST /api/auth/login': { body: { id: 'a1' } },
    })

    await api.post('/api/auth/login', { email: 'e@x.pt', password: 'p' })

    expect(server.calls.map(call => `${call.method} ${call.path}`)).toEqual(['GET /api/clients', 'POST /api/auth/login'])
    expect(server.calls[1].headers['x-xsrf-token']).toBe('fresh')
  })

  test('reads do not send the CSRF header', async () => {
    setCookie('abc123')
    const server= fakeServer({ 'GET /api/user/hubs/map': { body: [] } })

    await api.get('/api/user/hubs/map')

    expect(server.calls[0].headers['x-xsrf-token']).toBeUndefined()
  })

  test('an error answer becomes an ApiError with the server message and status', async () => {
    fakeServer({ 'GET /api/user/bookings/current': { status: 409, body: { message: 'You already have a booking.' } } })

    const error= await api.get<never>('/api/user/bookings/current').catch((e: ApiError) => e)

    expect(error).toBeInstanceOf(ApiError)
    expect(error.status).toBe(409)
    expect(error.message).toBe('You already have a booking.')
  })

  test('a known server message is shown in Portuguese', async () => {
    fakeServer({ 'POST /api/user/trips/current/end': { status: 409, body: { message: 'The vehicle is not at this hub. It is at HUB-07.' } } })
    setCookie('abc123')

    const error= await api.post<never>('/api/user/trips/current/end', { hubCode: 'HUB-01' }).catch((e: ApiError) => e)

    expect(error.message).toBe('O veículo não está neste hub. Está em HUB-07.')
  })

  test('an answer that is not JSON still gives a readable message', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => new Response('<html>Bad Gateway</html>', { status: 502 })))

    const error= await api.get<never>('/api/user/hubs/map').catch((e: ApiError) => e)

    expect(error.status).toBe(502)
    expect(error.message).toBe('O servidor não respondeu como esperado. Tente outra vez.')
  })

  test('an error without a body still has a readable message', async () => {
    fakeServer({ 'GET /api/user/trips/current': { status: 500 } })

    const error= await api.get<never>('/api/user/trips/current').catch((e: ApiError) => e)

    expect(error.status).toBe(500)
    expect(error.message).toBe('O servidor não respondeu como esperado. Tente outra vez.')
  })

  test('an empty answer resolves to undefined', async () => {
    setCookie('abc123')
    fakeServer({ 'DELETE /api/user/payment-method': { status: 204 } })

    await expect(api.del('/api/user/payment-method')).resolves.toBeUndefined()
  })
})
