import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { apiFetch } from './client'
import type { Scooter } from './types'

export type RideStatus = 'aktywny' | 'wstrzymany' | 'zakonczony' | 'nieoplacony' | 'anulowany'

/** `Ride` as returned by `POST /api/scooters/{id}/rent` and `GET /api/rides/active` (docs/api.md, issue #21). */
export type Ride = {
  id: number
  hulajnoga: Scooter
  status: RideStatus
  rozpoczecie: string
  zakonczenie: string | null
  /** Elapsed seconds (live while the ride runs). */
  czasSek: number
  dystansKm: number
  koszt: number
  /** Live cost of a running ride (`GET /api/rides/active`). */
  kosztBiezacy?: number
  oplataDodatkowa: number
  start: { szerokosc: number; dlugosc: number }
  koniec: { szerokosc: number; dlugosc: number } | null
}

/** `POST /api/scooters/{id}/reserve` → 200. */
export type Reservation = { hulajnoga: Scooter; zarezerwowanaDo: string }

/** How long a reservation holds a scooter (docs/api.md: 10 minutes). */
export const RESERVATION_MS = 10 * 60_000

export const ridesKeys = {
  active: ['rides', 'active'] as const,
}

/** `GET /api/rides/active` – the caller's running ride, or `null` on `204` (no ride). */
export function useActiveRide() {
  return useQuery({
    queryKey: ridesKeys.active,
    queryFn: async ({ signal }): Promise<Ride | null> =>
      (await apiFetch<Ride | undefined>('/rides/active', { signal })) ?? null,
  })
}

/** `POST /api/scooters/{id}/reserve`. Errors: 409 `NIEDOSTEPNA` / `AKTYWNA_REZERWACJA`. */
export function useReserve() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (scooterId: number) =>
      apiFetch<Reservation>(`/scooters/${scooterId}/reserve`, { method: 'POST' }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['scooters'] }),
  })
}

/** `DELETE /api/scooters/{id}/reserve` (204). Error: 404 when there is nothing to release. */
export function useCancelReservation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (scooterId: number) =>
      apiFetch<void>(`/scooters/${scooterId}/reserve`, { method: 'DELETE' }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['scooters'] }),
  })
}
