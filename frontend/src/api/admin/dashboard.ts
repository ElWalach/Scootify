import { useQuery } from '@tanstack/react-query'
import type { Priority, ScooterStatus } from '../../components/ui'
import { apiFetch, apiUrl } from '../client'
import type { ReportCategory, ScooterRef } from '../reports'
import type { Page, Scooter } from '../types'

/** Query keys under the `admin` prefix, so admin mutations can invalidate the whole area in one call. */
export const adminDashboardKeys = {
  dashboard: ['admin', 'dashboard'] as const,
  scooters: (query: AdminScootersQuery) => ['admin', 'scooters', query] as const,
}

// ── DTOs (docs/api.md: "Admin – dashboard & rentals", "Admin – fleet") ──

export type AdminDashboard = {
  kpi: {
    wUzyciu: number
    dostepne: number
    wSerwisie: number
    doNaladowania: number
    zarezerwowane: number
    /** Revenue of the calendar day (PLN): rides, penalties and packages. */
    przychodDzis: number
    przychodWczoraj: number
    noweZgloszeniaDzis: number
    /** Scooters with battery below 10 %. */
    krytyczneBaterie: number
  }
  /** Always all five statuses, in the order dostepna, zarezerwowana, w_uzyciu, do_naladowania, w_serwisie. */
  rozkladStatusow: { status: ScooterStatus; liczba: number }[]
  /** Top 5 unresolved reports: pilne → wysoki → sredni → niski, oldest first within a priority. */
  biezaceZgloszenia: DashboardReport[]
}

export type DashboardReport = {
  id: number
  hulajnoga: ScooterRef
  kategoria: ReportCategory
  priorytet: Priority
  /** Local time `yyyy-MM-dd'T'HH:mm:ss`. */
  utworzono: string
}

/** One item of `GET /api/admin/scooters`: the catalog `Scooter` plus the admin-only columns. */
export type AdminScooter = Scooter & {
  numerSeryjny: string
  dataZakupu: string
  online: boolean
  /** Start of the latest non-cancelled ride, or `null`. */
  ostatniPrzejazd: string | null
  /** Fault reports not yet `rozwiazane`. */
  otwarteZgloszenia: number
}

export type AdminScootersQuery = { strona?: number; liczba?: number }

// ── Hooks ──

/** How often the live fleet map refreshes (spec A-1). */
export const FLEET_POLL_MS = 10_000

/** Default page size for the fleet map: the backend maximum (`liczba` ≤ 100). */
const FLEET_PAGE_SIZE = 100

/** `GET /api/admin/dashboard` – KPI counters, status distribution and current reports. */
export function useAdminDashboard() {
  return useQuery({
    queryKey: adminDashboardKeys.dashboard,
    queryFn: ({ signal }) => apiFetch<AdminDashboard>('/admin/dashboard', { signal }),
  })
}

/**
 * `GET /api/admin/scooters` – all scooters in every status, polled every `FLEET_POLL_MS` for the live map.
 * Polling pauses while the tab is in the background (`refetchIntervalInBackground: false`).
 */
export function useAdminScooters(query: AdminScootersQuery = { liczba: FLEET_PAGE_SIZE }) {
  return useQuery({
    queryKey: adminDashboardKeys.scooters(query),
    queryFn: ({ signal }) =>
      apiFetch<Page<AdminScooter>>('/admin/scooters', { query: { ...query }, signal }),
    refetchInterval: FLEET_POLL_MS,
    refetchIntervalInBackground: false,
  })
}

/** Link to the CSV export of one day's rentals (“Raport dzienny”), served by the backend as an attachment. */
export function dailyRentalsCsvUrl(day: string): string {
  const params = new URLSearchParams({ od: day, do: day })
  return `${apiUrl('/admin/rentals.csv')}?${params.toString()}`
}
