import type { BadgeTone, ScooterStatus } from '../../../components/ui'
import type { AdminScooter } from '../../../api/admin/dashboard'
import type { ReportCategory } from '../../../api/reports'
import { LOW_BATTERY_THRESHOLD } from '../../../components/map/pins'

const LOCALE = 'pl-PL'

const countFormatter = new Intl.NumberFormat(LOCALE, { useGrouping: 'always' })
// Whole złoty: the dashboard shows "18 420 zł" (no grosze), unlike `formatPLN`.
const plnWholeFormatter = new Intl.NumberFormat(LOCALE, {
  style: 'currency',
  currency: 'PLN',
  maximumFractionDigits: 0,
  useGrouping: 'always',
})
const signedPercentFormatter = new Intl.NumberFormat(LOCALE, {
  signDisplay: 'exceptZero',
  maximumFractionDigits: 1,
})
const dateFormatter = new Intl.DateTimeFormat(LOCALE, {
  weekday: 'long',
  day: 'numeric',
  month: 'long',
  year: 'numeric',
})

/** `formatCount(1200)` → `"1 200"`. */
export const formatCount = (value: number): string => countFormatter.format(value)

/** `formatRevenue(18420)` → `"18 420 zł"`. */
export const formatRevenue = (amount: number): string => plnWholeFormatter.format(amount)

/** Header date: `formatDashboardDate(new Date(2026, 10, 16))` → `"Poniedziałek, 16 listopada 2026 · Kraków"`. */
export function formatDashboardDate(now: Date): string {
  const raw = dateFormatter.format(now)
  const capitalised = raw.charAt(0).toUpperCase() + raw.slice(1)
  return `${capitalised} · Kraków`
}

/** Local calendar day as `yyyy-MM-dd` (not UTC, so it matches the backend's Europe/Warsaw day). */
export function toIsoDay(date: Date): string {
  const y = date.getFullYear()
  const m = String(date.getMonth() + 1).padStart(2, '0')
  const d = String(date.getDate()).padStart(2, '0')
  return `${y}-${m}-${d}`
}

/**
 * Day-over-day change of revenue for the KPI badge: `+6,4%` (success) or `−3,2%` (danger).
 * Returns `undefined` when yesterday had no revenue, since a percentage would be meaningless.
 */
export function revenueDelta(
  today: number,
  yesterday: number,
): { text: string; tone: BadgeTone } | undefined {
  if (!(yesterday > 0)) return undefined
  const percent = Math.round(((today - yesterday) / yesterday) * 1000) / 10
  return {
    text: `${signedPercentFormatter.format(percent)}%`,
    tone: percent >= 0 ? 'success' : 'danger',
  }
}

/** Share of the fleet in percent, rounded: `shareOfFleet(862, 1188)` → `73`. Zero fleet → `0`. */
export function shareOfFleet(part: number, total: number): number {
  return total > 0 ? Math.round((part / total) * 100) : 0
}

/** Relative age of a report for the list: `"12 min temu"`, `"1 h temu"`, `"2 dni temu"`. */
export function formatTimeAgo(value: string, now: Date): string {
  const minutes = Math.max(0, Math.floor((now.getTime() - new Date(value).getTime()) / 60_000))
  if (minutes < 60) return `${minutes} min temu`
  const hours = Math.floor(minutes / 60)
  if (hours < 24) return `${hours} h temu`
  const days = Math.floor(hours / 24)
  return `${days} ${days === 1 ? 'dzień' : 'dni'} temu`
}

export const CATEGORY_LABEL: Record<ReportCategory, string> = {
  bateria: 'Rozładowana bateria',
  hamulec: 'Uszkodzony hamulec',
  opona: 'Przebita opona',
  oswietlenie: 'Oświetlenie',
  kod_qr: 'Nieczytelny kod QR',
  inne: 'Inne',
}

// ── Fleet map filters ──

export type FleetFilter = 'all' | 'faults' | 'lowBattery'

export const FLEET_FILTER_LABEL: Record<FleetFilter, string> = {
  all: 'Wszystkie',
  faults: 'Usterki',
  lowBattery: `Bateria < ${LOW_BATTERY_THRESHOLD}%`,
}

/** "Usterki" = in service or with an open fault report; "Bateria < 20%" = battery below the pin threshold. */
export function matchesFleetFilter(scooter: AdminScooter, filter: FleetFilter): boolean {
  switch (filter) {
    case 'faults':
      return scooter.status === 'w_serwisie' || scooter.otwarteZgloszenia > 0
    case 'lowBattery':
      return scooter.bateria < LOW_BATTERY_THRESHOLD
    default:
      return true
  }
}

// ── Status distribution ──

/** Segment colour per status: the same tones as the status badges (docs/design/tokens.md). */
export const STATUS_SEGMENT_CLASS: Record<ScooterStatus, string> = {
  dostepna: 'bg-success-fg',
  zarezerwowana: 'bg-brand',
  w_uzyciu: 'bg-info-fg',
  do_naladowania: 'bg-warning-fg',
  w_serwisie: 'bg-danger-fg',
}

export const STATUS_TEXT_CLASS: Record<ScooterStatus, string> = {
  dostepna: 'text-success-fg',
  zarezerwowana: 'text-brand',
  w_uzyciu: 'text-info-fg',
  do_naladowania: 'text-warning-fg',
  w_serwisie: 'text-danger-fg',
}

/** Plural legend labels, as in the design ("Dostępne", "W użyciu", …). */
export const STATUS_LEGEND_LABEL: Record<ScooterStatus, string> = {
  dostepna: 'Dostępne',
  zarezerwowana: 'Zarezerwowane',
  w_uzyciu: 'W użyciu',
  do_naladowania: 'Do naładowania',
  w_serwisie: 'W serwisie',
}

/** Width of each segment in percent of the total, in the same order as the input; zero total → all `0`. */
export function segmentWidths(counts: { status: ScooterStatus; liczba: number }[]) {
  const total = counts.reduce((sum, { liczba }) => sum + liczba, 0)
  return counts.map(({ status, liczba }) => ({
    status,
    liczba,
    percent: total > 0 ? (liczba / total) * 100 : 0,
  }))
}
