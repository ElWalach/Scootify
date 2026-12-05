import { BatteryLow, ClipboardCheck, MapPin, Truck, Wrench } from 'lucide-react'
import type { LucideIcon } from 'lucide-react'
import type { ServiceMapScooter, ServiceTask, ServiceTaskType } from '../../../api/service/tasks'
import { LOW_BATTERY_THRESHOLD } from '../../../components/map/pins'
import type { LatLng, PinVariant } from '../../../components/map/types'
import { formatKm } from '../../../lib/format'
import { categoryLabel } from '../../client/reports/categories'

export const TASK_TYPE_ICON: Record<ServiceTaskType, LucideIcon> = {
  bateria: BatteryLow,
  naprawa: Wrench,
  relokacja: Truck,
  poza_strefa: MapPin,
  przeglad: ClipboardCheck,
}

/** Polish count of vehicles: "1 pojazd", "3 pojazdy", "5 pojazdów". */
export function vehiclesLabel(count: number): string {
  const ones = count % 10
  const tens = count % 100
  if (count === 1) return `${count} pojazd`
  if (ones >= 2 && ones <= 4 && (tens < 12 || tens > 14)) return `${count} pojazdy`
  return `${count} pojazdów`
}

/** Headline of a task row/card, e.g. "Bateria 4% — wymiana" or "Uszkodzony hamulec". */
export function taskTitle(task: ServiceTask): string {
  switch (task.typ) {
    case 'bateria':
      return task.hulajnoga ? `Bateria ${task.hulajnoga.bateria}% — wymiana` : 'Wymiana baterii'
    case 'naprawa':
      return task.zgloszenie ? categoryLabel(task.zgloszenie.kategoria) : 'Naprawa'
    case 'relokacja':
      return `Relokacja ${vehiclesLabel(task.hulajnogi.length)}`
    case 'poza_strefa':
      return 'Pojazd poza strefą'
    case 'przeglad':
      return 'Przegląd hulajnogi'
  }
}

/** Second line: the scooter code, or the target zone of a relocation. */
export function taskSubtitle(task: ServiceTask): string | null {
  if (task.typ === 'relokacja') {
    return task.strefaDocelowa ? `→ ${task.strefaDocelowa.nazwa}` : null
  }
  return task.hulajnoga?.kodQr ?? null
}

/** `350` → `"350 m"`, `1200` → `"1,2 km"`; `null` (no point to measure from) → `null`. */
export function formatDistance(meters: number | null): string | null {
  if (meters === null) return null
  return meters < 1000 ? `${Math.round(meters)} m` : formatKm(meters / 1000)
}

/**
 * Where the serwisant has to drive: the scooter, or for a relocation the first vehicle not delivered yet.
 * `null` when there is nothing to drive to.
 */
export function taskPoint(task: ServiceTask): LatLng | null {
  if (task.hulajnoga) return { lat: task.hulajnoga.szerokosc, lng: task.hulajnoga.dlugosc }
  const next = task.hulajnogi.find((item) => item.status !== 'dostarczona')
  return next ? { lat: next.hulajnoga.szerokosc, lng: next.hulajnoga.dlugosc } : null
}

/** Google Maps directions to a point, opened in a new tab by "Nawiguj". */
export function mapsDirectionsUrl({ lat, lng }: LatLng): string {
  return `https://www.google.com/maps/dir/?api=1&destination=${lat},${lng}`
}

/**
 * Screen opened by "Rozpocznij" once the task is started, by type. `null` for types with no step screen yet
 * (poza strefą, przegląd): the caller stays on the page.
 */
export function startTarget(task: ServiceTask): string | null {
  switch (task.typ) {
    case 'bateria':
      return `/serwis/skanuj?zadanie=${task.id}`
    case 'naprawa':
      return task.zgloszenie ? `/serwis/naprawy/${task.zgloszenie.id}` : null
    case 'relokacja':
      return `/serwis/relokacja/${task.id}`
    default:
      return null
  }
}

/** Tasks that can still be started (`otwarte`, or `w_toku` to resume). */
export function isOpenTask(task: ServiceTask): boolean {
  return task.status === 'otwarte' || task.status === 'w_toku'
}

// ── Operations map filters ──

/** Chips above the map. A scooter is shown when it matches any selected chip; none selected = all scooters. */
export type MapFilter = 'bateria' | 'usterki' | 'pozaStrefa' | 'relokacja'

export const MAP_FILTER_ORDER: MapFilter[] = ['bateria', 'usterki', 'pozaStrefa', 'relokacja']

export const MAP_FILTER_LABEL: Record<MapFilter, string> = {
  bateria: `Bateria < ${LOW_BATTERY_THRESHOLD}%`,
  usterki: 'Usterki',
  pozaStrefa: 'Poza strefą',
  relokacja: 'Relokacja',
}

/**
 * Battery is the scooter's own level (the chip says "Bateria < 20%"). The other chips use `powod`, the strongest
 * reason the map reports, so a scooter with two reasons appears under the stronger one.
 */
export function matchesMapFilter(scooter: ServiceMapScooter, filter: MapFilter): boolean {
  switch (filter) {
    case 'bateria':
      return scooter.bateria < LOW_BATTERY_THRESHOLD
    case 'usterki':
      return scooter.powod === 'usterka'
    case 'pozaStrefa':
      return scooter.powod === 'poza_strefa'
    case 'relokacja':
      return scooter.powod === 'relokacja'
  }
}

/** Pin look per reason: faults dark, low battery orange, relocation blue, out-of-zone brand. */
export function servicePinVariant(scooter: ServiceMapScooter): PinVariant {
  switch (scooter.powod) {
    case 'usterka':
      return 'fault'
    case 'relokacja':
      return 'inUse'
    case 'poza_strefa':
      return 'available'
    default:
      return 'lowBattery'
  }
}
