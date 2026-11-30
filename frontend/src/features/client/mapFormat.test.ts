import { describe, expect, it } from 'vitest'
import { formatDistance, scooterCount } from './mapFormat'

describe('mapFormat', () => {
  it('formats distances in metres and kilometres', () => {
    expect(formatDistance(119.6)).toBe('120 m')
    expect(formatDistance(1450)).toBe('1,5 km')
  })

  it('inflects "hulajnoga"', () => {
    expect(scooterCount(0)).toBe('0 hulajnóg')
    expect(scooterCount(1)).toBe('1 hulajnoga')
    expect(scooterCount(3)).toBe('3 hulajnogi')
    expect(scooterCount(7)).toBe('7 hulajnóg')
    expect(scooterCount(12)).toBe('12 hulajnóg')
    expect(scooterCount(22)).toBe('22 hulajnogi')
  })
})
