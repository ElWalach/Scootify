import type { RideHistoryItem, RidePeriod } from '../../../api/rideHistory'
import { formatPLN } from '../../../lib/format'

export const PERIOD_OPTIONS: { value: RidePeriod; label: string }[] = [
  { value: 'ten_miesiac', label: 'Ten miesiąc' },
  { value: 'poprzedni_miesiac', label: 'Poprzedni' },
  { value: 'wszystkie', label: 'Wszystkie' },
]

export const DEFAULT_PERIOD: RidePeriod = 'ten_miesiac'

/** Unknown or missing `?okres=` falls back to the default period (the API would answer 400 for it). */
export function parsePeriod(raw: string | null): RidePeriod {
  return PERIOD_OPTIONS.some((o) => o.value === raw) ? (raw as RidePeriod) : DEFAULT_PERIOD
}

/** "11,25 zł" (drops ",00" as in the design: "142 zł"). */
export const formatAmount = (amount: number) => formatPLN(amount).replace(/,00(?=\s)/, '')

/** Whole minutes, at least 1 for a ride that ran at all: 540 s → "9 min"; no end time → "–". */
export function formatMinutes(seconds: number | null): string {
  if (seconds === null) return '–'
  return `${Math.max(seconds > 0 ? 1 : 0, Math.round(seconds / 60))} min`
}

/** "Kazimierz → Rynek Główny"; a missing end is left out rather than shown as "null". */
export function formatRoute(skad: string | null, dokad: string | null): string {
  if (skad && dokad) return `${skad} → ${dokad}`
  return skad ?? dokad ?? 'Trasa nieznana'
}

const timeFormatter = new Intl.DateTimeFormat('pl-PL', { hour: '2-digit', minute: '2-digit' })
const dayFormatter = new Intl.DateTimeFormat('pl-PL', { day: 'numeric', month: 'short' })
const dayYearFormatter = new Intl.DateTimeFormat('pl-PL', {
  day: 'numeric',
  month: 'short',
  year: 'numeric',
})
const dayStart = (d: Date) => new Date(d.getFullYear(), d.getMonth(), d.getDate()).getTime()

/** "08:12" for an ISO local time (no offset) – read as local time, like the backend's. */
export const formatRideTime = (iso: string) => timeFormatter.format(new Date(iso))

/** Local calendar day as `yyyy-MM-dd`, used as the grouping key. */
export function dayKey(iso: string): string {
  const d = new Date(iso)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}

/** "Dziś" · "Wczoraj" · "12 lis" (year added when it is not the current one). */
export function dayLabel(iso: string, now: Date = new Date()): string {
  const date = new Date(iso)
  const days = Math.round((dayStart(now) - dayStart(date)) / 86_400_000)
  if (days === 0) return 'Dziś'
  if (days === 1) return 'Wczoraj'
  return date.getFullYear() === now.getFullYear()
    ? dayFormatter.format(date)
    : dayYearFormatter.format(date)
}

export type RideDayGroup = { key: string; label: string; rides: RideHistoryItem[] }

/** Keeps the API order (newest first) and groups consecutive rides of the same local day. */
export function groupRidesByDay(rides: RideHistoryItem[], now: Date = new Date()): RideDayGroup[] {
  const groups: RideDayGroup[] = []
  for (const ride of rides) {
    const key = dayKey(ride.rozpoczecie)
    const last = groups[groups.length - 1]
    if (last && last.key === key) last.rides.push(ride)
    else groups.push({ key, label: dayLabel(ride.rozpoczecie, now), rides: [ride] })
  }
  return groups
}
