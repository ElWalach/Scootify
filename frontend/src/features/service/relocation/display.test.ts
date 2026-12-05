import { describe, expect, it } from 'vitest'
import {
  relocationViewFixture,
  relocationZoneFixture,
} from '../../../test/fixtures/service/relocation'
import { DEFAULT_CENTER } from '../../../components/map'
import {
  deliveredCount,
  isRelocationDone,
  pointInPolygon,
  relocationZone,
  routeTarget,
  zoneCentre,
} from './display'

const square: [number, number][] = [
  [0, 0],
  [0, 10],
  [10, 10],
  [10, 0],
]

describe('pointInPolygon', () => {
  it('is true for points inside and false outside the ring', () => {
    expect(pointInPolygon({ lat: 5, lng: 5 }, square)).toBe(true)
    expect(pointInPolygon({ lat: 11, lng: 5 }, square)).toBe(false)
    expect(pointInPolygon({ lat: 5, lng: -1 }, square)).toBe(false)
  })

  it('works for the zone of the fixture', () => {
    const inside = { lat: 50.0615, lng: 19.937 }
    const outside = { lat: 50.04, lng: 19.9 }
    expect(pointInPolygon(inside, relocationZoneFixture.wielokat)).toBe(true)
    expect(pointInPolygon(outside, relocationZoneFixture.wielokat)).toBe(false)
  })
})

describe('relocationZone / zoneCentre', () => {
  it('maps the target zone to a demand-zone layer', () => {
    expect(relocationZone(relocationViewFixture())).toEqual({
      id: 4,
      nazwa: 'Rynek Główny',
      typ: 'popyt',
      wielokat: relocationZoneFixture.wielokat,
    })
  })

  it('has no layer when the zone no longer exists', () => {
    expect(relocationZone(relocationViewFixture({ strefaDocelowa: null }))).toBeNull()
  })

  it('centres on the zone, or on the city centre without a centroid', () => {
    expect(zoneCentre(relocationViewFixture())).toEqual({ lat: 50.0615, lng: 19.937 })
    expect(
      zoneCentre(
        relocationViewFixture({ strefaDocelowa: { ...relocationZoneFixture, srodek: null } }),
      ),
    ).toEqual(DEFAULT_CENTER)
  })
})

describe('routeTarget', () => {
  it('leads to the zone while a vehicle is in the van', () => {
    expect(routeTarget(relocationViewFixture())).toEqual({ lat: 50.0615, lng: 19.937 })
  })

  it('leads to the next vehicle to pick up when the van is empty', () => {
    const view = relocationViewFixture()
    view.pojazdy[1].status = 'do_pobrania'
    const next = view.pojazdy[1].hulajnoga
    expect(routeTarget(view)).toEqual({ lat: next.szerokosc, lng: next.dlugosc })
  })

  it('is null once everything is delivered', () => {
    const view = relocationViewFixture()
    view.pojazdy.forEach((vehicle) => (vehicle.status = 'dostarczona'))
    expect(routeTarget(view)).toBeNull()
  })
})

describe('progress', () => {
  it('counts the delivered vehicles', () => {
    expect(deliveredCount(relocationViewFixture())).toEqual({ done: 1, total: 3 })
  })

  it('is finished when every vehicle is delivered or the task is closed', () => {
    const view = relocationViewFixture()
    expect(isRelocationDone(view)).toBe(false)

    view.pojazdy.forEach((vehicle) => (vehicle.status = 'dostarczona'))
    expect(isRelocationDone(view)).toBe(true)

    const closed = relocationViewFixture()
    closed.zadanie.status = 'wykonane'
    expect(isRelocationDone(closed)).toBe(true)
  })
})
