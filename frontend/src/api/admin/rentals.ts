import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { apiFetch, apiUrl } from '../client'
import type { ScooterRef } from '../reports'
import type { Page } from '../types'

// ── DTOs (docs/api.md: "Admin – dashboard & rentals") ──

export type RentalStatus = 'aktywny' | 'zakonczony' | 'nieoplacony' | 'anulowany'

export type RentalSort = 'rozpoczecie' | '-rozpoczecie' | 'koszt' | '-koszt' | 'czas' | '-czas'

export type Rental = {
  id: number
  /** `W-` + ride id, zero-padded to 6 digits. */
  numer: string
  klient: { id: number; imieNazwisko: string; email: string | null }
  hulajnoga: ScooterRef
  /** `yyyy-MM-dd'T'HH:mm:ss` (Europe/Warsaw). */
  rozpoczecie: string
  /** Ride length in seconds; still-running rides count up to now, cancelled rides without an end: 0. */
  czasSek: number
  /** Fare + extra fees, PLN. */
  koszt: number
  status: RentalStatus
}

/** Filters and paging of `GET /api/admin/rentals` (and of its CSV export, which ignores `strona`/`liczba`). */
export type RentalQuery = {
  status?: RentalStatus
  q?: string
  /** `YYYY-MM-DD`, inclusive. */
  od?: string
  /** `YYYY-MM-DD`, inclusive. */
  do?: string
  sort?: RentalSort
  strona?: number
  liczba?: number
}

export const adminRentalKeys = {
  all: ['admin', 'rentals'] as const,
  list: (query: RentalQuery) => ['admin', 'rentals', 'list', query] as const,
}

/** `GET /api/admin/rentals` – paged rides of all users. Keeps the previous page on screen while the next loads. */
export function useAdminRentals(query: RentalQuery, enabled = true) {
  return useQuery({
    queryKey: adminRentalKeys.list(query),
    queryFn: ({ signal }) => apiFetch<Page<Rental>>('/admin/rentals', { query, signal }),
    placeholderData: keepPreviousData,
    enabled,
  })
}

/**
 * URL of `GET /api/admin/rentals.csv` for the given filters, for a plain `<a href>` (no fetch).
 * Paging is dropped: the export always covers every matching row (up to the server limit).
 */
export function rentalsCsvUrl({ status, q, od, do: doTo, sort }: RentalQuery): string {
  const params = new URLSearchParams()
  const entries: [string, string | undefined][] = [
    ['status', status],
    ['q', q],
    ['od', od],
    ['do', doTo],
    ['sort', sort],
  ]
  for (const [key, value] of entries) {
    if (value) params.set(key, value)
  }
  const qs = params.toString()
  return `${apiUrl('/admin/rentals.csv')}${qs ? `?${qs}` : ''}`
}
