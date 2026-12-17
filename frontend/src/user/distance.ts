interface Located {
  lat: number
  lon: number
}

const EARTH_RADIUS_M= 6_371_000

function radians(degrees: number): number {
  return degrees * Math.PI / 180
}

export function metresBetween(from: Located, to: Located): number {
  const dLat= radians(to.lat - from.lat)
  const dLon= radians(to.lon - from.lon)
  const a= Math.sin(dLat / 2) ** 2 + Math.cos(radians(from.lat)) * Math.cos(radians(to.lat)) * Math.sin(dLon / 2) ** 2
  return 2 * EARTH_RADIUS_M * Math.asin(Math.sqrt(a))
}

export function nearestFirst<T extends Located>(places: T[], from: Located | null): T[] {
  if (!from) {
    return places
  }
  return [...places].sort((a, b) => metresBetween(from, a) - metresBetween(from, b))
}
