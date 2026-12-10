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

export interface Notification {
  id: string
  type: string
  message: string
  createdAt: string
  readAt: string | null
}
