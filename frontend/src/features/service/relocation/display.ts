import type { RelocationVehicleStatus, RelocationView } from '../../../api/service/relocation'
import type { BadgeTone } from '../../../components/ui'
import type { LatLng, Zone } from '../../../components/map/types'
import { DEFAULT_CENTER } from '../../../components/map'

export const VEHICLE_STATUS: Record<RelocationVehicleStatus, { label: string; tone: BadgeTone }> = {
  do_pobrania: { label: 'Do pobrania', tone: 'neutral' },
  w_vanie: { label: 'W vanie', tone: 'info' },
  dostarczona: { label: 'Dostarczona', tone: 'success' },
}

/** Ray-casting test; `ring` is `[lat, lng]` vertices (the zone polygon of docs/api.md). */
export function pointInPolygon(point: LatLng, ring: [number, number][]): boolean {
  let inside = false
  for (let i = 0, j = ring.length - 1; i < ring.length; j = i++) {
    const [latI, lngI] = ring[i]
    const [latJ, lngJ] = ring[j]
    const crosses =
      lngI > point.lng !== lngJ > point.lng &&
      point.lat < ((latJ - latI) * (point.lng - lngI)) / (lngJ - lngI) + latI
    if (crosses) inside = !inside
  }
  return inside
}

/**
 * The target zone as a map layer. The API does not send a zone type; the relocation target is drawn as a
 * "Strefa popytu" (the Figma reference), which also gives the tooltip its label.
 */
export function relocationZone(view: RelocationView): Zone | null {
  const zone = view.strefaDocelowa
  if (!zone) return null
  return { id: zone.id, nazwa: zone.nazwa, typ: 'popyt', wielokat: zone.wielokat }
}

/** Centre of the target zone, falling back to the city centre (an empty polygon has no `srodek`). */
export function zoneCentre(view: RelocationView): LatLng {
  const centre = view.strefaDocelowa?.srodek
  return centre ? { lat: centre[0], lng: centre[1] } : DEFAULT_CENTER
}

/**
 * Where the serwisant drives next: to the zone while a vehicle is in the van, otherwise to the first vehicle still
 * to pick up. `null` once there is nothing left to drive to.
 */
export function routeTarget(view: RelocationView): LatLng | null {
  if (view.pojazdy.some((vehicle) => vehicle.status === 'w_vanie')) {
    const centre = view.strefaDocelowa?.srodek
    return centre ? { lat: centre[0], lng: centre[1] } : null
  }
  const next = view.pojazdy.find((vehicle) => vehicle.status === 'do_pobrania')
  return next ? { lat: next.hulajnoga.szerokosc, lng: next.hulajnoga.dlugosc } : null
}

/** The relocation is finished once every vehicle is delivered (the task then becomes `wykonane`). */
export function isRelocationDone(view: RelocationView): boolean {
  return view.zadanie.status === 'wykonane' || view.pojazdy.every((v) => v.status === 'dostarczona')
}

export function deliveredCount(view: RelocationView): { done: number; total: number } {
  return {
    done: view.pojazdy.filter((v) => v.status === 'dostarczona').length,
    total: view.pojazdy.length,
  }
}
