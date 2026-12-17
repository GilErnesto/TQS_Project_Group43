import { render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import type { Account, HubOnMap, Trip, Zone } from '../api/types'
import { AuthContext } from '../auth/session'
import { fakeServer } from '../test/http'
import { HubMap } from './HubMap'
import { UserHome } from './UserHome'

const ZONE: Zone= {
  id: 'z1',
  clientId: 'c1',
  name: 'Vila Pouca de Aguiar',
  area: { type: 'Polygon', coordinates: [[[-7.78, 41.4], [-7.5, 41.4], [-7.5, 41.6], [-7.78, 41.6], [-7.78, 41.4]]] },
}

const ACCOUNT: Account= { id: 'a1', name: 'Emma', email: 'emma@example.com', role: 'USER', clientId: null, status: 'ACTIVE' }

const HUBS: HubOnMap[]= [
  { code: 'HUB-01', clientId: 'c1', name: 'Vila Pouca', lat: 41.5006, lon: -7.6447, available: { E_BIKE: 1, E_SCOOTER: 0 } },
]

const TRIP: Trip= {
  id: 't1', vehicleCode: 'EB-001', status: 'ACTIVE', startHubCode: 'HUB-01', startedAt: new Date().toISOString(),
  endHubCode: null, endedAt: null, billedMinutes: null, overtimeMinutes: null, pricePerMinute: null,
  overtimeRatePerMinute: null, normalAmount: null, overtimeAmount: null, finalAmount: null,
}

function mapWith(closeUp: boolean) {
  return render(<HubMap hubs={[]} zones={[ZONE]} selected={null} me={null} vehicle={null} focus={null} closeUp={closeUp}
                        route={null} destination={null} picking={false} onPick={vi.fn()} onSelect={vi.fn()} onZoom={vi.fn()} />)
}

function home() {
  return render(
    <AuthContext.Provider value={{ account: ACCOUNT, loading: false, login: vi.fn(), logout: vi.fn() }}>
      <MemoryRouter>
        <UserHome />
      </MemoryRouter>
    </AuthContext.Provider>,
  )
}

beforeEach(() => {
  document.cookie= 'XSRF-TOKEN=t; path=/'
})
afterEach(() => vi.unstubAllGlobals())

describe('zones on the user map', () => {
  test('zones are drawn with the full stroke when the map shows the whole region', () => {
    const { container }= mapWith(false)

    expect(container.querySelector('path[stroke="#B81F33"]')).toHaveAttribute('stroke-width', '3')
  })

  test('zones keep a thinner stroke when the map is zoomed in', () => {
    const { container }= mapWith(true)

    expect(container.querySelector('path[stroke="#B81F33"]')).toHaveAttribute('stroke-width', '1.5')
  })

  test('the legend stays visible while zones are drawn', async () => {
    fakeServer({
      'GET /api/user/hubs/map': { body: HUBS },
      'GET /api/user/zones': { body: [ZONE] },
    })
    home()

    expect(await screen.findByText('Circule dentro da linha vermelha')).toBeInTheDocument()
  })

  test('without an active trip or booking all the zones are asked for', async () => {
    const server= fakeServer({
      'GET /api/user/hubs/map': { body: HUBS },
      'GET /api/user/zones': { body: [ZONE] },
    })
    home()

    await screen.findByText('Circule dentro da linha vermelha')
    expect(server.calls.map(call => call.path)).toContain('/api/user/zones')
    expect(server.calls.some(call => call.path.includes('clientId'))).toBe(false)
  })

  test('with an active trip only the zones of its hub client are asked for', async () => {
    const server= fakeServer({
      'GET /api/user/hubs/map': { body: HUBS },
      'GET /api/user/trips/current': { body: TRIP },
      'GET /api/user/zones?clientId=c1': { body: [ZONE] },
    })
    home()

    await waitFor(() => expect(server.calls.map(call => call.path)).toContain('/api/user/zones?clientId=c1'))
    expect(await screen.findByText('Circule dentro da linha vermelha')).toBeInTheDocument()
  })
})
