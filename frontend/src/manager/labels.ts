import type { ClientTicket, KpiPeriod, VehicleState } from '../api/types'

const oneDecimal= new Intl.NumberFormat('pt-PT', { minimumFractionDigits: 1, maximumFractionDigits: 1 })
const wholeOrDecimal= new Intl.NumberFormat('pt-PT', { maximumFractionDigits: 2 })
const dayMonth= new Intl.DateTimeFormat('pt-PT', { day: 'numeric', month: 'long', timeZone: 'UTC' })
const dayMonthYear= new Intl.DateTimeFormat('pt-PT', { day: 'numeric', month: 'long', year: 'numeric', timeZone: 'UTC' })
const monthYear= new Intl.DateTimeFormat('pt-PT', { month: 'long', year: 'numeric', timeZone: 'UTC' })
const dayOnly= new Intl.DateTimeFormat('pt-PT', { day: 'numeric', timeZone: 'UTC' })
const weekday= new Intl.DateTimeFormat('pt-PT', { weekday: 'short', day: 'numeric', timeZone: 'UTC' })

export const stateName: Record<VehicleState, string>= {
  AVAILABLE: 'Disponível',
  RESERVED: 'Reservado',
  IN_USE: 'Em viagem',
  UNAVAILABLE: 'Bateria baixa',
  MAINTENANCE: 'Em manutenção',
  RETIRED: 'Fora da frota',
}

export const stateCount: Record<VehicleState, [string, string]>= {
  AVAILABLE: ['disponível', 'disponíveis'],
  RESERVED: ['reservado', 'reservados'],
  IN_USE: ['em viagem', 'em viagem'],
  UNAVAILABLE: ['com bateria baixa', 'com bateria baixa'],
  MAINTENANCE: ['em manutenção', 'em manutenção'],
  RETIRED: ['fora da frota', 'fora da frota'],
}

export const ticketStatusName: Record<ClientTicket['status'], string>= {
  OPEN: 'Aberto',
  ASSIGNED: 'Atribuído',
  CLOSED: 'Fechado',
}

function date(iso: string): Date {
  return new Date(`${iso}T00:00:00Z`)
}

export function percentOf(rate: number): string {
  return `${oneDecimal.format(rate * 100)} %`
}

export function percent(value: number | null): string {
  return value === null ? 'Sem dados' : `${oneDecimal.format(value)} %`
}

export function target(value: number | null): string {
  return value === null ? 'sem meta' : `${wholeOrDecimal.format(value)} %`
}

export function minutesText(total: number): string {
  const hours= Math.floor(total / 60)
  const minutes= total % 60
  if (hours === 0) {
    return `${minutes} min`
  }
  return minutes === 0 ? `${hours} h` : `${hours} h ${minutes} min`
}

export function periodText(period: KpiPeriod, from: string, to: string): string {
  if (period === 'DAY') {
    return dayMonthYear.format(date(from))
  }
  if (period === 'MONTH') {
    return monthYear.format(date(from))
  }
  const sameMonth= from.slice(0, 7) === to.slice(0, 7)
  const start= sameMonth ? dayOnly.format(date(from)) : dayMonth.format(date(from))
  return `Semana de ${start} a ${dayMonth.format(date(to))}`
}

export function dayName(iso: string): string {
  return weekday.format(date(iso))
}

export function todayInLisbon(now= new Date()): string {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'Europe/Lisbon' }).format(now)
}
