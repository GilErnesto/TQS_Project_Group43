import type { Severity, TicketView, VehicleState, VehicleToRepair } from '../api/types'

export const FAULTS: [string, string][]= [
  ['MOTOR', 'Motor'],
  ['BRAKE', 'Travões'],
  ['BATTERY', 'Bateria'],
  ['GPS', 'GPS'],
]

export const severityName: Record<Severity, string>= {
  BLOCKING: 'Bloqueante',
  MINOR: 'Menor',
}

const stateName: Record<VehicleState, string>= {
  AVAILABLE: 'disponível',
  RESERVED: 'reservado',
  IN_USE: 'em viagem',
  UNAVAILABLE: 'indisponível',
  MAINTENANCE: 'em manutenção',
  RETIRED: 'fora da frota',
}

export function faultName(code: string | null): string {
  if (!code) {
    return 'Por indicar'
  }
  return FAULTS.find(([value]) => value === code)?.[1] ?? code
}

function hoursAndMinutes(total: number): string {
  const hours= Math.floor(total / 60)
  const minutes= total % 60
  if (hours === 0) {
    return `${minutes} min`
  }
  return minutes === 0 ? `${hours} h` : `${hours} h ${minutes} min`
}

export function timeLeftText(minutes: number): string {
  return minutes < 0 ? `Atrasado há ${hoursAndMinutes(-minutes)}` : `Faltam ${hoursAndMinutes(minutes)}`
}

export function markerLabel(vehicle: VehicleToRepair): string {
  if (!vehicle.ticket) {
    return 'novo'
  }
  if (vehicle.ticket.timeLeft < 0) {
    return 'atraso'
  }
  return vehicle.ticket.timeLeft < 60 ? '<1 h' : `${Math.floor(vehicle.ticket.timeLeft / 60)} h`
}

export function urgencyClass(ticket: TicketView | null): string {
  if (!ticket) {
    return 'new'
  }
  return { OVERDUE: 'overdue', DUE_SOON: 'due-soon', ON_TRACK: 'on-track' }[ticket.urgency]
}

export function whoHasIt(ticket: TicketView, me: string): string {
  if (!ticket.assignee) {
    return 'Ninguém pegou ainda'
  }
  return ticket.assignee.id === me ? 'Consigo' : `Com ${ticket.assignee.name}`
}

export function afterClosing(state: VehicleState): string {
  if (state === 'AVAILABLE') {
    return 'O veículo voltou a estar disponível.'
  }
  if (state === 'UNAVAILABLE') {
    return 'O veículo fica indisponível até a bateria carregar.'
  }
  return `O veículo está ${stateName[state]}.`
}
