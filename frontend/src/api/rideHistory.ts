import { useInfiniteQuery } from '@tanstack/react-query'
import { apiFetch } from './client'
import type { Page } from './types'

/** Ride history (docs/api.md "My account": `GET /api/me/rides`, issue #26). */

/** `okres` query values: ten_miesiac (default), poprzedni_miesiac, wszystkie. */
export type RidePeriod = 'ten_miesiac' | 'poprzedni_miesiac' | 'wszystkie'

export type RideHistoryItem = {
  id: number
  /** Local time `yyyy-MM-dd'T'HH:mm:ss` (Europe/Warsaw). */
  rozpoczecie: string
  zakonczenie: string | null
  /** Seconds between start and end; `null` when the ride has no end time (docs/api.md). */
  czasSek: number | null
  dystansKm: number
  koszt: number
  oplataDodatkowa: number
  status: 'zakonczony' | 'nieoplacony'
  hulajnoga: { id: number; kodQr: string }
  skad: string | null
  dokad: string | null
}

/** Covers the whole period, not only the returned page. `kwota` = sum of `koszt` + `oplataDodatkowa`. */
export type RideHistorySummary = { liczba: number; km: number; kwota: number }

export type RideHistoryPage = Page<RideHistoryItem> & { podsumowanie: RideHistorySummary }

export const RIDE_HISTORY_PAGE_SIZE = 20

export const rideHistoryKeys = {
  all: ['rideHistory'] as const,
  period: (okres: RidePeriod) => ['rideHistory', okres] as const,
}

/** `GET /api/me/rides?okres=&strona=&liczba=` – newest first; `fetchNextPage` loads older rides. */
export function useRideHistory(okres: RidePeriod) {
  return useInfiniteQuery({
    queryKey: rideHistoryKeys.period(okres),
    initialPageParam: 1,
    queryFn: ({ pageParam, signal }) =>
      apiFetch<RideHistoryPage>('/me/rides', {
        query: { okres, strona: pageParam, liczba: RIDE_HISTORY_PAGE_SIZE },
        signal,
      }),
    getNextPageParam: (last) =>
      last.strona * last.liczba < last.razem ? last.strona + 1 : undefined,
  })
}
