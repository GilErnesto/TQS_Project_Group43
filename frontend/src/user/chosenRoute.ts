import type { SuggestedRoute } from '../api/types'
import type { Point } from '../map/motion'

const KEY= 'penedomove.chosen-route'

export type RouteKind= 'scenic' | 'fastest'

export interface ChosenRoute {
  vehicleCode: string
  hubCode: string
  kind: RouteKind
  destination: Point | null
  route: SuggestedRoute
}

function isChosenRoute(value: unknown): value is ChosenRoute {
  const chosen= value as Partial<ChosenRoute> | null
  return typeof chosen?.vehicleCode === 'string' && typeof chosen.hubCode === 'string'
    && Array.isArray(chosen.route?.path) && Array.isArray(chosen.route.pointsOfInterest)
}

/** The chosen route is kept in this browser, so a reload during the booking or the trip does not lose it. */
export function savedRoute(): ChosenRoute | null {
  try {
    const value: unknown= JSON.parse(localStorage.getItem(KEY) ?? 'null')
    return isChosenRoute(value) ? value : null
  } catch {
    return null
  }
}

export function saveRoute(chosen: ChosenRoute | null) {
  if (chosen) {
    localStorage.setItem(KEY, JSON.stringify(chosen))
  } else {
    localStorage.removeItem(KEY)
  }
}

export function sameRoute(one: SuggestedRoute, other: SuggestedRoute): boolean {
  return one.endHubCode === other.endHubCode && JSON.stringify(one.path) === JSON.stringify(other.path)
}

/** Where the route goes, for screens that no longer show the hub it starts from. */
export function routeSummary({ route, hubCode }: ChosenRoute): string {
  return route.endHubCode === hubCode ? 'Volta ao hub de partida' : `Até ${route.endHubName}`
}
