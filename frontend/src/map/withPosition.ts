import type { Point } from './motion'

export function withPosition<T extends { position: Point | null }>(vehicles: T[]): (T & { position: Point })[] {
  return vehicles.filter((vehicle): vehicle is T & { position: Point } => vehicle.position !== null)
}
