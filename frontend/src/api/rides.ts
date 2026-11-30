import { skipToken, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { QueryClient } from '@tanstack/react-query'
import { meKey } from './auth'
import { accountKeys } from './account'
import { ApiError, apiFetch } from './client'
import { rideHistoryKeys } from './rideHistory'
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
  /** Live cost of a running ride (`GET /api/rides/active`); `null` in the `rent` response. */
  kosztBiezacy?: number | null | undefined
  oplataDodatkowa: number
  start: { szerokosc: number; dlugosc: number }
  koniec: { szerokosc: number; dlugosc: number } | null
}

/** `rozliczenie` of `POST /api/rides/{id}/end`: `razem = odblokowanie + (minuty − zPakietu) × stawka − rabat + oplataDodatkowa`. */
export type RideSettlement = {
  odblokowanie: number
  minuty: number
  stawka: number
  zPakietu: number
  rabat: number
  oplataDodatkowa: number
  razem: number
}

/** `POST /api/rides/{id}/end` → `200`. */
export type RideSummary = {
  przejazd: Ride
  rozliczenie: RideSettlement
  saldoPo: number
  pozaStrefa: boolean
}

/** `POST /api/scooters/{id}/reserve` → 200. */
export type Reservation = { hulajnoga: Scooter; zarezerwowanaDo: string }

/** How long a reservation holds a scooter (docs/api.md: 10 minutes). */
export const RESERVATION_MS = 10 * 60_000

/** `GET /api/rides/active` is polled this often while a ride exists (the map and ride screens). */
export const RIDE_POLL_MS = 5_000

export const ridesKeys = {
  active: ['rides', 'active'] as const,
  /** Filled from the `end` response (query cache only, never storage); there is no GET for a summary. */
  summary: (rideId: number) => ['rides', 'summary', rideId] as const,
}

/**
 * `GET /api/rides/active` – the caller's running ride, or `null` on `204` (no ride).
 * Polls every 5 s while a ride exists and stops once there is none.
 */
export function useActiveRide() {
  return useQuery({
    queryKey: ridesKeys.active,
    queryFn: async ({ signal }): Promise<Ride | null> =>
      (await apiFetch<Ride | undefined>('/rides/active', { signal })) ?? null,
    refetchInterval: (query) => (query.state.data ? RIDE_POLL_MS : false),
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

/**
 * A `GET /api/rides/active` that is already in flight would overwrite the answer of a mutation that starts now
 * (rent, pause, resume, end), so it is cancelled first.
 */
function cancelActiveRideQueries(queryClient: QueryClient) {
  return queryClient.cancelQueries({ queryKey: ridesKeys.active })
}

/**
 * `POST /api/scooters/{id}/rent` → `201` `Ride`. Errors: 409 `AKTYWNY_PRZEJAZD`, `NIEDOSTEPNA`, `BRAK_SRODKOW`
 * (`komunikat` names the amount). Sets the active ride in the cache right away. On `AKTYWNY_PRZEJAZD` the active
 * ride is refetched, so the caller is sent to the ride that is already running.
 */
export function useRentScooter() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (scooterId: number) =>
      apiFetch<Ride>(`/scooters/${scooterId}/rent`, { method: 'POST' }),
    onMutate: () => cancelActiveRideQueries(queryClient),
    onSuccess: (ride) => {
      queryClient.setQueryData(ridesKeys.active, ride)
      void queryClient.invalidateQueries({ queryKey: ['scooters'] })
    },
    onError: (error) => {
      if (error instanceof ApiError && error.kod === 'AKTYWNY_PRZEJAZD') {
        void queryClient.invalidateQueries({ queryKey: ridesKeys.active })
      }
    },
  })
}

/** After a ride ends: the balance (`me`, wallet, ledger), history and the fleet are stale. */
function invalidateAfterEnd(queryClient: QueryClient) {
  void queryClient.invalidateQueries({ queryKey: ridesKeys.active })
  void queryClient.invalidateQueries({ queryKey: meKey })
  void queryClient.invalidateQueries({ queryKey: accountKeys.wallet })
  void queryClient.invalidateQueries({ queryKey: accountKeys.transactions })
  void queryClient.invalidateQueries({ queryKey: rideHistoryKeys.all })
  void queryClient.invalidateQueries({ queryKey: ['scooters'] })
}

function useRideAction(action: 'pause' | 'resume') {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (rideId: number) =>
      apiFetch<Ride>(`/rides/${rideId}/${action}`, { method: 'POST' }),
    onMutate: () => cancelActiveRideQueries(queryClient),
    onSuccess: (ride) => {
      queryClient.setQueryData(ridesKeys.active, ride)
    },
  })
}

/** `POST /api/rides/{id}/pause`. Errors: 409 `KONFLIKT` (already paused or finished). */
export function usePauseRide() {
  return useRideAction('pause')
}

/** `POST /api/rides/{id}/resume`. Errors: 409 `KONFLIKT` (not paused or finished). */
export function useResumeRide() {
  return useRideAction('resume')
}

/**
 * `POST /api/rides/{id}/end` (no body: the server simulates the end point). Stores the summary in the query cache
 * under `ridesKeys.summary` and invalidates everything the settlement changed. The active ride is not cleared
 * here: the page leaves for the summary, so an empty "no ride" state must not flash in between.
 * Errors: 409 `KONFLIKT` (already finished).
 */
export function useEndRide() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (rideId: number) =>
      apiFetch<RideSummary>(`/rides/${rideId}/end`, { method: 'POST' }),
    onMutate: () => cancelActiveRideQueries(queryClient),
    onSuccess: (summary) => {
      queryClient.setQueryData(ridesKeys.summary(summary.przejazd.id), summary)
      invalidateAfterEnd(queryClient)
    },
  })
}

/** The summary of a ride that ended in this browser session (cache only). `data` is `undefined` after a reload. */
export function useRideSummary(rideId: number | undefined) {
  return useQuery<RideSummary>({
    queryKey: ridesKeys.summary(rideId ?? 0),
    queryFn: skipToken,
    staleTime: Infinity,
  })
}
