import type { Account, ChangeAction, ClientType, Role, StateChangeCause, Urgency } from '../api/types'

const pct= new Intl.NumberFormat('pt-PT', { maximumFractionDigits: 2 })

export const clientTypeName: Record<ClientType, string>= {
  MUNICIPALITY: 'Município',
  PARISH_COUNCIL: 'Junta de freguesia',
  TOURISM_COMPANY: 'Empresa de turismo',
}

export const roleName: Record<Role, string>= {
  USER: 'Utilizador',
  CLIENT_MANAGER: 'Gestor de cliente',
  TECHNICIAN: 'Técnico',
  ADMIN: 'Administrador',
}

export const statusName: Record<Account['status'], string>= {
  ACTIVE: 'Ativa',
  PENDING_PASSWORD: 'À espera de palavra-passe',
  DEACTIVATED: 'Desativada',
}

export const causeName: Record<StateChangeCause, string>= {
  TELEMETRY: 'Telemetria',
  BOOKING: 'Reserva',
  TRIP: 'Viagem',
  TICKET: 'Ticket',
  MANUAL: 'À mão',
}

export const actionName: Record<ChangeAction, string>= {
  CREATED: 'Criado',
  UPDATED: 'Alterado',
  REMOVED: 'Removido',
}

export const urgencyName: Record<Urgency, string>= {
  OVERDUE: 'Atrasados',
  DUE_SOON: 'Prazo a acabar',
  ON_TRACK: 'Dentro do prazo',
}

export function percent(value: number): string {
  return `${pct.format(value)} %`
}

export function count(value: number, one: string, many: string): string {
  return `${value} ${value === 1 ? one : many}`
}

export function decimal(text: string): number {
  return Number(text.trim().replace(',', '.'))
}
