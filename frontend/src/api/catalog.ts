import { keepPreviousData, useMutation, useQuery } from '@tanstack/react-query'
import { apiFetch } from './client'
import type {
  ContactRequest,
  Page,
  Pricing,
  Scooter,
  ScooterDetail,
  ScooterQuery,
  Stats,
  Zone,
  ZoneType,
} from './types'

/** Query keys – use these for invalidation instead of ad-hoc arrays. */
export const catalogKeys = {
  scooters: (q: ScooterQuery) => ['scooters', q] as const,
  scooter: (id: number) => ['scooters', 'detail', id] as const,
  pricing: ['pricing'] as const,
  zones: (typ?: ZoneType) => ['zones', typ ?? 'all'] as const,
  stats: ['stats'] as const,
}

/** Serialises a ScooterQuery for apiFetch: `status` arrays become a comma list (`status=a,b`). */
export function scooterQueryParams(q: ScooterQuery): Record<string, string | number | undefined> {
  const { status, ...rest } = q
  return { ...rest, status: status && status.length > 0 ? status.join(',') : undefined }
}

export const fetchScooters = (q: ScooterQuery, signal?: AbortSignal) =>
  apiFetch<Page<Scooter>>('/scooters', { query: scooterQueryParams(q), signal })

type PollOptions = { refetchInterval?: number | false; enabled?: boolean }

/** `GET /api/scooters` – pass `refetchInterval` (ms) for live maps; keeps previous data while filters change. */
export function useScooters(
  q: ScooterQuery,
  { refetchInterval = false, enabled = true }: PollOptions = {},
) {
  return useQuery({
    queryKey: catalogKeys.scooters(q),
    queryFn: ({ signal }) => fetchScooters(q, signal),
    placeholderData: keepPreviousData,
    refetchInterval,
    refetchIntervalInBackground: false,
    enabled,
  })
}

/** `GET /api/scooters/{id}` */
export function useScooter(id: number | undefined) {
  return useQuery({
    queryKey: catalogKeys.scooter(id ?? 0),
    queryFn: ({ signal }) => apiFetch<ScooterDetail>(`/scooters/${id}`, { signal }),
    enabled: id !== undefined && id > 0,
  })
}

/** `GET /api/pricing` – active tariffs in display order (rarely changes → long staleTime). */
export function usePricing() {
  return useQuery({
    queryKey: catalogKeys.pricing,
    queryFn: ({ signal }) => apiFetch<Pricing[]>('/pricing', { signal }),
    staleTime: 5 * 60_000,
  })
}

/** `GET /api/zones[?typ=]` */
export function useZones(typ?: ZoneType) {
  return useQuery({
    queryKey: catalogKeys.zones(typ),
    queryFn: ({ signal }) => apiFetch<Zone[]>('/zones', { query: { typ }, signal }),
    staleTime: 5 * 60_000,
  })
}

/** `GET /api/stats` – hero numbers. */
export function useStats() {
  return useQuery({
    queryKey: catalogKeys.stats,
    queryFn: ({ signal }) => apiFetch<Stats>('/stats', { signal }),
    staleTime: 60_000,
  })
}

/** `POST /api/contact` → `{ id }`; errors: 400 WALIDACJA (with `pola`), 429 ZA_DUZO_ZAPYTAN. */
export function useSendContact() {
  return useMutation({
    mutationFn: (body: ContactRequest) =>
      apiFetch<{ id: number }>('/contact', { method: 'POST', body }),
  })
}
