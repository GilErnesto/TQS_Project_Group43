import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import type { AvailableVehicle, SuggestedRoute } from '../api/types'
import { fakeServer } from '../test/http'
import { RoutesPanel } from './RoutesPanel'

const VEHICLE: AvailableVehicle= { code: 'EB-001', type: 'E_BIKE', batteryPercent: 87 }

const ECOPISTA: SuggestedRoute= {
  endHubCode: 'HUB-02',
  endHubName: 'Pedras Salgadas',
  distanceMetres: 3200,
  climbMetres: 40,
  estimatedMinutes: 17,
  estimatedBatteryPercent: 9,
  pointsOfInterest: [
    { name: 'Aldeia de Nuzedo', kind: 'POI', lat: 41.515, lon: -7.6293 },
    { name: 'Miradouro da encosta da Padrela', kind: 'VIEWPOINT', lat: 41.518, lon: -7.6078 },
  ],
  path: [{ lat: 41.5006, lon: -7.6447 }, { lat: 41.515, lon: -7.629 }, { lat: 41.542, lon: -7.603 }],
}

const CASTELO: SuggestedRoute= {
  endHubCode: 'HUB-01',
  endHubName: 'Vila Pouca de Aguiar',
  distanceMetres: 5400,
  climbMetres: 120,
  estimatedMinutes: 31,
  estimatedBatteryPercent: 14,
  pointsOfInterest: [{ name: 'Castelo de Aguiar da Pena', kind: 'POI', lat: 41.476, lon: -7.6692 }],
  path: [{ lat: 41.5006, lon: -7.6447 }, { lat: 41.476, lon: -7.6692 }, { lat: 41.5006, lon: -7.6447 }],
}

const DESTINATION= { lat: 41.54, lon: -7.6 }

interface Overrides {
  destination?: typeof DESTINATION | null
  picking?: boolean
}

function open(overrides: Overrides= {}) {
  const handlers= { onDraw: vi.fn(), onPicking: vi.fn(), onBack: vi.fn() }
  render(<RoutesPanel vehicle={VEHICLE} hubCode="HUB-01" destination={overrides.destination ?? null}
                      picking={overrides.picking ?? false} {...handlers} />)
  return handlers
}

beforeEach(() => {
  document.cookie= 'XSRF-TOKEN=t; path=/'
})
afterEach(() => vi.unstubAllGlobals())

describe('scenic routes', () => {
  test('asks for the scenic routes of the vehicle and shows what each one takes', async () => {
    const server= fakeServer({ 'GET /api/user/routes/scenic': { body: [ECOPISTA, CASTELO] } })
    open()

    const first= await screen.findByRole('button', { name: /Até Pedras Salgadas/ })
    expect(server.calls[0].path).toBe('/api/user/routes/scenic?vehicleCode=EB-001')
    expect(within(first).getByText('3,2 km')).toBeInTheDocument()
    expect(within(first).getByText('40 m')).toBeInTheDocument()
    expect(within(first).getByText('17 min')).toBeInTheDocument()
    expect(within(first).getByText('9 %')).toBeInTheDocument()
    expect(within(first).getByText('Passa por Aldeia de Nuzedo e Miradouro da encosta da Padrela.')).toBeInTheDocument()
  })

  test('a route that ends where the ride starts is a loop back to this hub', async () => {
    fakeServer({ 'GET /api/user/routes/scenic': { body: [CASTELO] } })
    open()

    expect(await screen.findByRole('button', { name: /Volta a este hub/ })).toBeInTheDocument()
  })

  test('the first route is drawn on the map and a chosen one replaces it', async () => {
    fakeServer({ 'GET /api/user/routes/scenic': { body: [ECOPISTA, CASTELO] } })
    const { onDraw }= open()

    await screen.findByRole('button', { name: /Até Pedras Salgadas/ })
    expect(onDraw).toHaveBeenLastCalledWith(ECOPISTA)
    expect(screen.getByRole('button', { name: /Até Pedras Salgadas/ })).toHaveAttribute('aria-pressed', 'true')

    await userEvent.click(screen.getByRole('button', { name: /Volta a este hub/ }))

    expect(onDraw).toHaveBeenLastCalledWith(CASTELO)
    expect(screen.getByRole('button', { name: /Volta a este hub/ })).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByRole('button', { name: /Até Pedras Salgadas/ })).toHaveAttribute('aria-pressed', 'false')
  })

  test('says so when no scenic route is within reach of the battery', async () => {
    fakeServer({ 'GET /api/user/routes/scenic': { body: [] } })
    const { onDraw }= open()

    expect(await screen.findByText('Não há percursos panorâmicos ao alcance da bateria deste veículo.')).toBeInTheDocument()
    expect(onDraw).toHaveBeenLastCalledWith(null)
  })

  test('a refusal is shown in Portuguese and can be tried again', async () => {
    let attempts= 0
    fakeServer({
      'GET /api/user/routes/scenic': () => (++attempts === 1
        ? { status: 409, body: { message: 'The vehicle is not at a hub ready to be used.' } }
        : { body: [ECOPISTA] }),
    })
    open()

    expect(await screen.findByRole('alert')).toHaveTextContent('Este veículo não está num hub pronto a ser usado.')
    await userEvent.click(screen.getByRole('button', { name: 'Tentar outra vez' }))

    expect(await screen.findByRole('button', { name: /Até Pedras Salgadas/ })).toBeInTheDocument()
  })

  test('going back hands control to the hub sheet', async () => {
    fakeServer({ 'GET /api/user/routes/scenic': { body: [] } })
    const { onBack }= open()

    await userEvent.click(screen.getByRole('button', { name: 'Voltar aos veículos' }))

    expect(onBack).toHaveBeenCalled()
  })
})

describe('fastest routes', () => {
  test('without a destination it asks the rider to mark one on the map and asks the server for nothing', async () => {
    const server= fakeServer({ 'GET /api/user/routes/scenic': { body: [] } })
    const { onPicking }= open()
    await screen.findByText('Não há percursos panorâmicos ao alcance da bateria deste veículo.')

    await userEvent.click(screen.getByLabelText('Mais rápidos'))

    expect(screen.getByText('Marque no mapa para onde quer ir. Mostramos os percursos até ao hub mais perto.')).toBeInTheDocument()
    expect(server.calls.some(call => call.path.includes('/fastest'))).toBe(false)
    await userEvent.click(screen.getByRole('button', { name: 'Marcar destino no mapa' }))
    expect(onPicking).toHaveBeenCalledWith(true)
  })

  test('while picking, the rider is told to tap the map and can give up', async () => {
    fakeServer({ 'GET /api/user/routes/scenic': { body: [] } })
    const { onPicking }= open({ picking: true })
    await userEvent.click(screen.getByLabelText('Mais rápidos'))

    expect(screen.getByRole('status')).toHaveTextContent('Toque no mapa onde quer chegar.')
    await userEvent.click(screen.getByRole('button', { name: 'Cancelar' }))
    expect(onPicking).toHaveBeenCalledWith(false)
  })

  test('with a destination it asks for the fastest routes to it and lists them', async () => {
    const server= fakeServer({
      'GET /api/user/routes/scenic': { body: [] },
      'GET /api/user/routes/fastest': { body: [ECOPISTA] },
    })
    const { onDraw }= open({ destination: DESTINATION })
    await userEvent.click(screen.getByLabelText('Mais rápidos'))

    expect(await screen.findByRole('button', { name: /Até Pedras Salgadas/ })).toBeInTheDocument()
    expect(server.calls.at(-1)?.path).toBe('/api/user/routes/fastest?vehicleCode=EB-001&lat=41.54&lon=-7.6')
    expect(onDraw).toHaveBeenLastCalledWith(ECOPISTA)
  })

  test('says so when there is no way to the hub closest to the destination', async () => {
    fakeServer({
      'GET /api/user/routes/scenic': { body: [] },
      'GET /api/user/routes/fastest': { body: [] },
    })
    open({ destination: DESTINATION })
    await userEvent.click(screen.getByLabelText('Mais rápidos'))

    expect(await screen.findByText(
      'Não há percurso até ao hub mais perto deste destino. Já pode estar nele, ou a bateria não chega.')).toBeInTheDocument()
  })

  test('a destination outside the map is refused in Portuguese', async () => {
    fakeServer({
      'GET /api/user/routes/scenic': { body: [] },
      'GET /api/user/routes/fastest': { status: 400, body: { message: 'The destination is out of range.' } },
    })
    open({ destination: DESTINATION })
    await userEvent.click(screen.getByLabelText('Mais rápidos'))

    expect(await screen.findByRole('alert')).toHaveTextContent('Escolha um destino dentro do mapa.')
  })

  test('changing the destination asks again and offers to mark another', async () => {
    const server= fakeServer({
      'GET /api/user/routes/scenic': { body: [] },
      'GET /api/user/routes/fastest': { body: [ECOPISTA] },
    })
    const handlers= { onDraw: vi.fn(), onPicking: vi.fn(), onBack: vi.fn() }
    const { rerender }= render(<RoutesPanel vehicle={VEHICLE} hubCode="HUB-01" destination={DESTINATION}
                                            picking={false} {...handlers} />)
    await userEvent.click(screen.getByLabelText('Mais rápidos'))
    await screen.findByRole('button', { name: /Até Pedras Salgadas/ })

    rerender(<RoutesPanel vehicle={VEHICLE} hubCode="HUB-01" destination={{ lat: 41.45, lon: -7.54 }}
                          picking={false} {...handlers} />)

    await vi.waitFor(() => expect(server.calls.at(-1)?.path)
      .toBe('/api/user/routes/fastest?vehicleCode=EB-001&lat=41.45&lon=-7.54'))
    await userEvent.click(screen.getByRole('button', { name: 'Mudar destino' }))
    expect(handlers.onPicking).toHaveBeenCalledWith(true)
  })
})
