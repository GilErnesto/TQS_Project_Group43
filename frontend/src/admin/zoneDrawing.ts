import type { Point } from '../map/motion'

export const VILA_POUCA: Point= { lat: 41.5006, lon: -7.6447 }

export function ringOf(points: Point[]): [number, number][] {
  const ring= points.map(point => [point.lon, point.lat] as [number, number])
  return ring.length > 0 ? [...ring, ring[0]] : ring
}

export function pointsOf(text: string): Point[] {
  return text.split('\n')
    .map(line => line.split(',').map(part => Number(part.trim())))
    .filter(parts => parts.length === 2 && parts.every(Number.isFinite))
    .map(([lat, lon]) => ({ lat, lon }))
}

export function textOf(points: Point[]): string {
  return points.map(point => `${point.lat.toFixed(5)}, ${point.lon.toFixed(5)}`).join('\n')
}
