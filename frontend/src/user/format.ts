import type { HubOnMap, VehicleType } from '../api/types'

const euroFormat= new Intl.NumberFormat('pt-PT', { style: 'currency', currency: 'EUR' })
const timeFormat= new Intl.DateTimeFormat('pt-PT', { hour: '2-digit', minute: '2-digit', timeZone: 'Europe/Lisbon' })
const dayFormat= new Intl.DateTimeFormat('pt-PT', { day: 'numeric', month: 'short', timeZone: 'Europe/Lisbon' })
const monthFormat= new Intl.DateTimeFormat('pt-PT', { month: 'long', year: 'numeric', timeZone: 'UTC' })

export const vehicleName: Record<VehicleType, string>= {
  E_BIKE: 'Bicicleta elétrica',
  E_SCOOTER: 'Trotinete elétrica',
}

export const vehicleNamePlural: Record<VehicleType, string>= {
  E_BIKE: 'bicicletas',
  E_SCOOTER: 'trotinetes',
}

export function euros(value: number | null | undefined): string {
  return euroFormat.format(value ?? 0)
}

export function clockTime(iso: string): string {
  return timeFormat.format(new Date(iso))
}

export function dayAndTime(iso: string): string {
  return `${dayFormat.format(new Date(iso))}, ${clockTime(iso)}`
}

export function monthName(month: string): string {
  return monthFormat.format(new Date(`${month}-01T00:00:00Z`))
}

export function currentMonth(now= new Date()): string {
  const parts= new Intl.DateTimeFormat('en-CA', { year: 'numeric', month: '2-digit', timeZone: 'Europe/Lisbon' })
    .formatToParts(now)
  const part= (type: string) => parts.find(p => p.type === type)?.value
  return `${part('year')}-${part('month')}`
}

export function duration(ms: number): string {
  const total= Math.max(0, Math.floor(ms / 1000))
  const hours= Math.floor(total / 3600)
  const minutes= Math.floor((total % 3600) / 60)
  const seconds= total % 60
  const pad= (n: number) => String(n).padStart(2, '0')
  return hours > 0 ? `${hours}:${pad(minutes)}:${pad(seconds)}` : `${pad(minutes)}:${pad(seconds)}`
}

export function plural(count: number, one: string, many: string): string {
  return `${count} ${count === 1 ? one : many}`
}

export function hubLabel(hub: HubOnMap): string {
  const bikes= hub.available.E_BIKE
  const scooters= hub.available.E_SCOOTER
  return `${hub.name}: ${plural(bikes + scooters, 'veículo disponível', 'veículos disponíveis')} (${plural(bikes, 'bicicleta', 'bicicletas')}, ${plural(scooters, 'trotinete', 'trotinetes')})`
}

const kmFormat= new Intl.NumberFormat('pt-PT', { maximumFractionDigits: 1 })

export function distanceText(metres: number): string {
  return metres < 1000 ? `${Math.round(metres / 10) * 10} m` : `${kmFormat.format(metres / 1000)} km`
}
