import { describe, expect, test } from 'vitest'
import { metresBetween, nearestFirst } from './distance'

describe('distance', () => {
  test('one degree of longitude on the equator is about 111 km', () => {
    expect(metresBetween({ lat: 0, lon: 0 }, { lat: 0, lon: 1 })).toBeCloseTo(111195, -2)
  })

  test('the same point is zero metres away', () => {
    expect(metresBetween({ lat: 40.64, lon: -8.65 }, { lat: 40.64, lon: -8.65 })).toBe(0)
  })

  test('sorts the places nearest first when the rider position is known', () => {
    const me= { lat: 40.64, lon: -8.65 }
    const far= { name: 'far', lat: 40.7, lon: -8.65 }
    const near= { name: 'near', lat: 40.641, lon: -8.65 }

    expect(nearestFirst([far, near], me).map(place => place.name)).toEqual(['near', 'far'])
  })

  test('keeps the given order when the rider position is unknown', () => {
    const far= { name: 'far', lat: 40.7, lon: -8.65 }
    const near= { name: 'near', lat: 40.641, lon: -8.65 }

    expect(nearestFirst([far, near], null).map(place => place.name)).toEqual(['far', 'near'])
  })
})
