import {
  keepPreviousData,
  useMutation,
  useQueries,
  useQuery,
  useQueryClient,
} from '@tanstack/react-query'
import type { QueryClient } from '@tanstack/react-query'
import { apiFetch } from '../client'
import type { ScooterStatus } from '../../components/ui'
import type { Scooter, Zone } from '../../components/map/types'
import type { Page } from '../types'

/** Hooks for `/api/admin/scooters*` and the form lookups (docs/api.md "Admin – fleet"). */

// ── DTOs ──
/** Admin item = catalog `Scooter` + serial, purchase date and admin-only columns. */
export type AdminScooter = Scooter & {
  numerSeryjny: string
  /** `yyyy-MM-dd`. */
  dataZakupu: string
  online: boolean
  /** ISO time of the latest non-cancelled ride, `null` if none. */
  ostatniPrzejazd: string | null
  otwarteZgloszenia: number
}

/** Body of `POST` / `PUT /api/admin/scooters`. `kodQr` is optional on create (auto code) and on update (keeps code). */
export type AdminScooterInput = {
  kodQr?: string
  modelId: number
  numerSeryjny: string
  dataZakupu: string
  strefaId: number
  bateria: number
  szerokosc: number
  dlugosc: number
  status?: ScooterStatus
}

export type AdminModel = {
  id: number
  producent: string
  nazwa: string
  maxPredkosc: number
  zasiegKm: number
}

export type AdminZone = Zone

export type ScooterHistoryEntry = {
  id: number
  zStatusu: ScooterStatus | null
  naStatus: ScooterStatus
  zmienil: { id: number; login: string } | null
  notatka: string | null
  zmieniono: string
}

/** Sort keys accepted by the admin list (`id` is the backend default). */
export type FleetSort = 'id' | 'kodQr' | 'bateria' | '-bateria'

export type AdminScooterQuery = {
  q?: string
  status?: ScooterStatus
  model?: number
  strefa?: number
  sort?: FleetSort
  strona?: number
  liczba?: number
}

export const FLEET_STATUSES: ScooterStatus[] = [
  'dostepna',
  'zarezerwowana',
  'w_uzyciu',
  'do_naladowania',
  'w_serwisie',
]

// ── Keys: everything fleet-related starts with `admin-fleet`, so one prefix invalidates it all ──
export const fleetKeys = {
  all: ['admin-fleet'] as const,
  list: (q: AdminScooterQuery) => ['admin-fleet', 'list', q] as const,
  counts: ['admin-fleet', 'counts'] as const,
  detail: (id: number) => ['admin-fleet', 'detail', id] as const,
  history: (id: number, strona: number) => ['admin-fleet', 'history', id, strona] as const,
  models: ['admin-fleet', 'models'] as const,
  zones: ['admin-fleet', 'zones'] as const,
}

/** After any write: the admin fleet and the public catalog (map, counts) are stale. */
function invalidateFleet(queryClient: QueryClient) {
  return Promise.all([
    queryClient.invalidateQueries({ queryKey: fleetKeys.all }),
    queryClient.invalidateQueries({ queryKey: ['scooters'] }),
  ])
}

// ── Queries ──

/** `GET /api/admin/scooters` – paged, filtered, sorted; keeps the previous page while filters change. */
export function useAdminScooters(query: AdminScooterQuery) {
  return useQuery({
    queryKey: fleetKeys.list(query),
    queryFn: ({ signal }) =>
      apiFetch<Page<AdminScooter>>('/admin/scooters', { query: { ...query }, signal }),
    placeholderData: keepPreviousData,
  })
}

/** `GET /api/admin/scooters/{id}`; disabled for ids that are not positive integers. */
export function useAdminScooter(id: number | undefined) {
  return useQuery({
    queryKey: fleetKeys.detail(id ?? 0),
    queryFn: ({ signal }) => apiFetch<AdminScooter>(`/admin/scooters/${id}`, { signal }),
    enabled: id !== undefined && Number.isInteger(id) && id > 0,
  })
}

/** Fleet size per status tab (whole fleet, not affected by the list filters): `razem` of a 1-item page. */
export function useFleetCounts() {
  const statuses: (ScooterStatus | undefined)[] = [undefined, ...FLEET_STATUSES]
  const results = useQueries({
    queries: statuses.map((status) => ({
      queryKey: [...fleetKeys.counts, status ?? 'all'],
      queryFn: ({ signal }: { signal: AbortSignal }) =>
        apiFetch<Page<AdminScooter>>('/admin/scooters', {
          query: { status, liczba: 1 },
          signal,
        }).then((page) => page.razem),
    })),
  })
  return Object.fromEntries(
    statuses.map((status, i) => [status ?? 'all', results[i].data]),
  ) as Record<ScooterStatus | 'all', number | undefined>
}

/** `GET /api/admin/scooters/{id}/history` – newest first. */
export function useAdminScooterHistory(id: number, strona: number, liczba = 5) {
  return useQuery({
    queryKey: fleetKeys.history(id, strona),
    queryFn: ({ signal }) =>
      apiFetch<Page<ScooterHistoryEntry>>(`/admin/scooters/${id}/history`, {
        query: { strona, liczba },
        signal,
      }),
    placeholderData: keepPreviousData,
  })
}

/** `GET /api/admin/models` – form lookup, ordered by manufacturer and name. */
export function useAdminModels() {
  return useQuery({
    queryKey: fleetKeys.models,
    queryFn: ({ signal }) => apiFetch<AdminModel[]>('/admin/models', { signal }),
    staleTime: 5 * 60_000,
  })
}

/** `GET /api/admin/zones` – form lookup, ordered by name. */
export function useAdminZones() {
  return useQuery({
    queryKey: fleetKeys.zones,
    queryFn: ({ signal }) => apiFetch<AdminZone[]>('/admin/zones', { signal }),
    staleTime: 5 * 60_000,
  })
}

// ── Mutations ──

/** `POST /api/admin/scooters` → 201. Errors: 400 / 409 with `pola` (`kodQr`, `numerSeryjny`). */
export function useCreateScooter() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: AdminScooterInput) =>
      apiFetch<AdminScooter>('/admin/scooters', { method: 'POST', body }),
    onSuccess: () => invalidateFleet(queryClient),
  })
}

/** `PUT /api/admin/scooters/{id}` – the status is not changed here (see `useChangeScooterStatus`). */
export function useUpdateScooter(id: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: AdminScooterInput) =>
      apiFetch<AdminScooter>(`/admin/scooters/${id}`, { method: 'PUT', body }),
    onSuccess: (updated) => {
      queryClient.setQueryData(fleetKeys.detail(id), updated)
      return invalidateFleet(queryClient)
    },
  })
}

/** `DELETE /api/admin/scooters/{id}` (204). Errors: 409 KONFLIKT with `komunikat` (history, active ride, …). */
export function useDeleteScooter() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => apiFetch<void>(`/admin/scooters/${id}`, { method: 'DELETE' }),
    onSuccess: () => invalidateFleet(queryClient),
  })
}

/** `PATCH /api/admin/scooters/{id}/status` `{ status, notatka? }`. Errors: 409 KONFLIKT (transition not allowed). */
export function useChangeScooterStatus(id: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: { status: ScooterStatus; notatka?: string }) =>
      apiFetch<AdminScooter>(`/admin/scooters/${id}/status`, { method: 'PATCH', body }),
    onSuccess: (updated) => {
      queryClient.setQueryData(fleetKeys.detail(id), updated)
      return invalidateFleet(queryClient)
    },
  })
}
