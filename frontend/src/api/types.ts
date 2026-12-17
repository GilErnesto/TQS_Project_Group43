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
  clientId: string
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

export interface PointOfInterest {
  name: string
  kind: 'VIEWPOINT' | 'POI'
  lat: number
  lon: number
}

export interface SuggestedRoute {
  endHubCode: string
  endHubName: string
  distanceMetres: number
  climbMetres: number
  estimatedMinutes: number
  estimatedBatteryPercent: number
  pointsOfInterest: PointOfInterest[]
  path: { lat: number; lon: number }[]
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
  vehiclePosition?: { lat: number; lon: number } | null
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

export interface Charge {
  id: string
  kind: 'TRIP' | 'NO_SHOW' | 'DAMAGE'
  tripId: string | null
  bookingId: string | null
  amount: number
  status: 'PENDING' | 'PAID' | 'UNPAID' | 'REFUNDED'
  createdAt: string
  dueAt: string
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
  position: { lat: number; lon: number } | null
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

export interface ClientTicketDetail extends ClientTicket {
  repairNotes: string | null
  damageCause: string | null
}

export interface ResidentRequestView {
  id: string
  accountId: string
  name: string
  email: string
  status: 'PENDING' | 'APPROVED' | 'REJECTED'
  requestedAt: string
}

export type ClientType= 'MUNICIPALITY' | 'PARISH_COUNCIL' | 'TOURISM_COMPANY'

export interface ClientTerms {
  name: string
  type: ClientType
  slaAvailabilityTargetPct: number
  slaTicketTargetPct: number
  commissionPct: number
}

export interface ClientDetails extends ClientTerms {
  id: string
}

export type ChangeAction= 'CREATED' | 'UPDATED' | 'REMOVED'

export interface ClientChange {
  clientId: string
  action: ChangeAction
  before: ClientTerms | null
  after: ClientTerms | null
  changedBy: string
  changedAt: string
}

export interface HubTerms {
  name: string
  location: { lat: number; lon: number }
  capacity: number
}

export interface AdminHub extends HubTerms {
  code: string
  clientId: string
  vehicles: number
}

export interface FleetVehicle {
  code: string
  type: VehicleType
  model: string
  state: VehicleState
  batteryPercent: number
  hubCode: string | null
  clientId: string
  clientName: string
  lastReadingAt: string | null
  telemetryOverdue: boolean
  position: { lat: number; lon: number } | null
}

export interface RegisteredVehicle {
  code: string
  type: VehicleType
  model: string
  clientId: string
  hubCode: string | null
  state: VehicleState
  batteryPercent: number
  lastReadingAt: string | null
}

export type StateChangeCause= 'TELEMETRY' | 'BOOKING' | 'TRIP' | 'TICKET' | 'MANUAL'

export interface VehicleHistoryEntry {
  from: VehicleState
  to: VehicleState
  hubCode: string | null
  cause: StateChangeCause
  changedBy: string | null
  changedAt: string
}

export interface ZoneAlertView {
  id: string
  vehicleCode: string
  userName: string
  userEmail: string
  zoneName: string
  position: { lat: number; lon: number }
  readingAt: string
  raisedAt: string
  status: 'OPEN' | 'CLOSED'
  closedAt: string | null
  closeReason: 'RETURNED' | 'ADMIN' | null
  closedBy: string | null
}

export interface RoleChange {
  accountId: string
  from: Role
  to: Role
  author: string
  at: string
}

export interface SentEmail {
  to: string
  subject: string
  body: string
  link: string | null
}

export interface AccountRef {
  id: string
  name: string
}

export interface TicketAssignment {
  from: AccountRef | null
  to: AccountRef
  changedBy: AccountRef
  changedAt: string
}

export interface HubChange {
  hubCode: string
  action: ChangeAction
  before: HubTerms | null
  after: HubTerms | null
  changedBy: string
  changedAt: string
}

export interface OrganisationUser {
  id: string
  name: string
  email: string
  role: Role
}

export type Billing= 'FREE' | 'CHARGED'

export interface ChargedTrip {
  id: string
  user: AccountRef
  startedAt: string
  endedAt: string | null
}

export interface AdminClosedTicket {
  id: string
  vehicleCode: string
  hubCode: string | null
  clientName: string
  faultCode: string
  severity: Severity
  openedAt: string
  closedAt: string
  closedWithinSla: boolean
  repairNotes: string | null
  damageCause: string | null
  billing: Billing
  chargedTrip: ChargedTrip | null
}

export interface TicketBilling {
  ticketId: string
  vehicleCode: string
  billing: Billing
  chargedTrip: ChargedTrip | null
}

export interface UnpaidCharge {
  id: string
  kind: 'TRIP' | 'NO_SHOW'
  vehicleCode: string
  chargedAt: string
  amount: number
  status: 'PENDING' | 'UNPAID'
}

export interface ClientRevenue {
  month: string
  commissionPct: number
  paidCharges: number
  totalCharged: number
  commission: number
  net: number
  unpaidTotal: number
  unpaid: UnpaidCharge[]
}

export type Weekday= 'MONDAY' | 'TUESDAY' | 'WEDNESDAY' | 'THURSDAY' | 'FRIDAY' | 'SATURDAY' | 'SUNDAY'

export interface RecurringBooking {
  id: string
  hubCode: string
  vehicleType: VehicleType | null
  days: Weekday[]
  time: string
  timeZone: string
  status: 'ACTIVE' | 'PAUSED' | 'DELETED'
  nextStartAt: string | null
}

export type RateProfile= 'RESIDENT' | 'TOURIST'

export interface RuleRate {
  vehicleType: VehicleType
  userProfile: RateProfile
  pricePerMinute: number
}

export interface ClientRules {
  validFrom: string
  maxDurationMinutes: number
  overtimeRatePerMinute: number
  noShowFee: number
  rates: RuleRate[]
}

export interface RefundedCharge {
  id: string
  kind: Charge['kind']
  amount: number
  status: Charge['status']
  refundedAt: string
}

export interface AdminCharge {
  id: string
  kind: Charge['kind']
  amount: number
  status: Charge['status']
  createdAt: string
  paidAt: string | null
  userName: string
  userEmail: string
  vehicleCode: string | null
  clientName: string | null
}
