import { describe, expect, it } from 'vitest'
import { distanceMeters } from './geo'

const rynek = { lat: 50.0614, lng: 19.9372 }

describe('distanceMeters', () => {
  it('is 0 for identical points', () => {
    expect(distanceMeters(rynek, rynek)).toBe(0)
  })

  it('matches a known distance (Kraków Rynek → Warszawa Centrum ≈ 252 km)', () => {
    const warszawa = { lat: 52.2297, lng: 21.0122 }
    expect(distanceMeters(rynek, warszawa) / 1000).toBeCloseTo(252, -1)
  })

  it('measures one degree of latitude as ≈ 111.2 km', () => {
    expect(distanceMeters({ lat: 0, lng: 0 }, { lat: 1, lng: 0 })).toBeCloseTo(111_195, -2)
  })

  it('is symmetric', () => {
    const wawel = { lat: 50.054, lng: 19.9353 }
    expect(distanceMeters(rynek, wawel)).toBeCloseTo(distanceMeters(wawel, rynek), 6)
  })

  it('gives a few hundred metres for nearby points', () => {
    const d = distanceMeters(rynek, { lat: 50.054, lng: 19.9353 })
    expect(d).toBeGreaterThan(800)
    expect(d).toBeLessThan(850)
  })
})
