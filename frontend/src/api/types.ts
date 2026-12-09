import type { MultiPolygon, Polygon } from 'geojson'

export type Role= 'USER' | 'CLIENT_MANAGER' | 'TECHNICIAN' | 'ADMIN'

export interface Account {
  id: string
  name: string
  email: string
  role: Role
  clientId: string | null
  status: 'ACTIVE' | 'PENDING_PASSWORD' | 'DEACTIVATED'
}

export interface Client {
  id: string
  name: string
  type: string
}

export type VehicleType= 'E_BIKE' | 'E_SCOOTER'

export interface HubOnMap {
  code: string
  name: string
  lat: number
  lon: number
  available: Record<VehicleType, number>
}

export interface AvailableVehicle {
  code: string
  type: VehicleType
  batteryPercent: number
}

export interface HubAvailability {
  hubCode: string
  hubName: string
  distanceMetres: number | null
  vehicles: AvailableVehicle[]
}

export interface Zone {
  id: string
  clientId: string
  name: string
  area: Polygon | MultiPolygon
}

export interface Booking {
  id: string
  vehicleCode: string
  hubCode: string
  status: 'ACTIVE' | 'STARTED' | 'EXPIRED' | 'CANCELLED'
  startAt: string
  holdUntil: string
}

export interface Cancellation {
  bookingId: string
  vehicleCode: string
  cancelledAt: string
  fee: number
}

export interface Trip {
  id: string
  vehicleCode: string
  status: 'ACTIVE' | 'ENDED'
  startHubCode: string
  startedAt: string
  endHubCode: string | null
  endedAt: string | null
  billedMinutes: number | null
  overtimeMinutes: number | null
  pricePerMinute: number | null
  overtimeRatePerMinute: number | null
  normalAmount: number | null
  overtimeAmount: number | null
  finalAmount: number | null
}

export interface PastTrip {
  id: string
  vehicleCode: string
  startHubCode: string
  endHubCode: string
  startedAt: string
  endedAt: string
  vehicleType: VehicleType
  billedMinutes: number
  overtimeMinutes: number
  overtimeAmount: number
  finalAmount: number
}

export interface NoShowFee {
  bookingId: string
  vehicleCode: string
  hubCode: string
  chargedAt: string
  amount: number
}

export interface TripMonth {
  month: string
  trips: PastTrip[]
  noShowFees: NoShowFee[]
  tripCount: number
  tripsTotal: number
  noShowFeesTotal: number
  totalCharged: number
}

export interface PaymentMethod {
  type: 'CARD' | 'MB_WAY'
  label: string
  createdAt: string
}

export interface ResidentRequest {
  id: string
  accountId: string
  clientId: string
  status: 'PENDING' | 'APPROVED' | 'REJECTED'
  requestedAt: string
}

export type Severity= 'BLOCKING' | 'MINOR'
export type Urgency= 'OVERDUE' | 'DUE_SOON' | 'ON_TRACK'
export type VehicleState= 'AVAILABLE' | 'RESERVED' | 'IN_USE' | 'UNAVAILABLE' | 'MAINTENANCE' | 'RETIRED'

export interface TicketView {
  id: string
  vehicleCode: string
  hubCode: string | null
  clientName: string
  faultCode: string
  severity: Severity
  status: 'OPEN' | 'ASSIGNED' | 'CLOSED'
  openedAt: string
  slaDeadline: string
  timeLeft: number
  urgency: Urgency
  assignee: { id: string; name: string } | null
}

export interface VehicleToRepair {
  code: string
  type: VehicleType
  hubCode: string | null
  lat: number | null
  lon: number | null
  lastReadingAt: string | null
  faultCode: string | null
  ticket: TicketView | null
}

export interface FaultAlert {
  id: string
  vehicleId: string
  hubId: string | null
  faultCode: string
  readingAt: string
  status: 'OPEN' | 'TICKETED'
  ticketId: string | null
}

export interface ClosedTicket {
  id: string
  vehicleCode: string
  status: 'CLOSED'
  closedAt: string
  slaDeadline: string
  closedWithinSla: boolean
  repairNotes: string
  damageCause: string
  vehicleState: VehicleState
}

export interface Notification {
  id: string
  type: string
  message: string
  createdAt: string
  readAt: string | null
}

export type KpiPeriod= 'DAY' | 'WEEK' | 'MONTH'

export interface Usage {
  trips: number
  minutesInUse: number
  utilizationRate: number
}

export interface HubKpi extends Usage {
  hubCode: string
  hubName: string
}

export interface VehicleTypeKpi extends Usage {
  vehicleType: VehicleType
}

export interface UsageKpis {
  period: KpiPeriod
  from: string
  to: string
  total: Usage
  byHub: HubKpi[]
  byVehicleType: VehicleTypeKpi[]
}

export interface DayAvailability {
  date: string
  availabilityPct: number | null
  belowTarget: boolean
}

export interface HubSla {
  hubCode: string
  hubName: string
  availabilityPct: number | null
  belowTarget: boolean
  days: DayAvailability[]
}

export interface SlaReport {
  period: KpiPeriod
  from: string
  to: string
  targets: { availabilityPct: number | null; ticketsWithinSlaPct: number | null }
  hubs: HubSla[]
  tickets: { due: number; withinSla: number; withinSlaPct: number | null; belowTarget: boolean }
}

export interface ClientVehicle {
  id: string
  type: VehicleType
  state: VehicleState
  batteryPercent: number
  hubCode: string | null
  lastReadingAt: string | null
}

export interface ClientHub {
  code: string
  name: string
  location: { lat: number; lon: number }
  capacity: number
  vehicles: number
}

export interface ClientTicket {
  id: string
  vehicleCode: string
  hubCode: string | null
  faultCode: string
  severity: Severity
  status: 'OPEN' | 'ASSIGNED' | 'CLOSED'
  openedAt: string
  slaDeadline: string
  closedAt: string | null
  closedWithinSla: boolean | null
}

export interface ResidentRequestView {
  id: string
  accountId: string
  name: string
  email: string
  status: 'PENDING' | 'APPROVED' | 'REJECTED'
  requestedAt: string
}
