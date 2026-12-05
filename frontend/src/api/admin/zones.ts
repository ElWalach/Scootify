import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { QueryClient } from '@tanstack/react-query'
import { apiFetch } from '../client'
import type { ZoneType } from '../types'

// ── DTOs (docs/api.md: "Admin – pricing & zones", "Zones – /api/admin/zones") ──

/** Zone as the admin sees it. `wielokat` is a ring of `[lat, lng]` pairs (no closing repeat). */
export type AdminZone = {
  id: number
  nazwa: string
  typ: ZoneType
  wielokat: [number, number][]
  /** Computed by the server: scooters assigned to the zone. */
  liczbaHulajnog: number
}

/** Body of `POST` / `PUT /api/admin/zones`. */
export type ZoneBody = Pick<AdminZone, 'nazwa' | 'typ' | 'wielokat'>

export const adminZoneKeys = {
  all: ['admin', 'zones'] as const,
}

/** `GET /api/admin/zones` → every zone ordered by name. */
export function useAdminZones() {
  return useQuery({
    queryKey: adminZoneKeys.all,
    queryFn: ({ signal }) => apiFetch<AdminZone[]>('/admin/zones', { signal }),
  })
}

/** Zone writes also change the public zone lists (`catalogKeys.zones(*)`, all start with `['zones']`). */
function invalidateZones(queryClient: QueryClient) {
  return Promise.all([
    queryClient.invalidateQueries({ queryKey: adminZoneKeys.all }),
    queryClient.invalidateQueries({ queryKey: ['zones'] }),
  ])
}

/**
 * Create (`id` omitted → `POST`, 201) or full update (`id` given → `PUT`, 200).
 * Errors: 400 WALIDACJA (`pola.wielokat`…), 409 KONFLIKT (`pola.nazwa`, name already used).
 */
export function useSaveZone() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, body }: { id?: number; body: ZoneBody }) =>
      id === undefined
        ? apiFetch<AdminZone>('/admin/zones', { method: 'POST', body })
        : apiFetch<AdminZone>(`/admin/zones/${id}`, { method: 'PUT', body }),
    onSuccess: () => invalidateZones(queryClient),
  })
}

/**
 * `DELETE /api/admin/zones/{id}` (204). Errors: 409 KONFLIKT while scooters or service tasks use the zone
 * (`komunikat` says which), 404 NIE_ZNALEZIONO.
 */
export function useDeleteZone() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => apiFetch<void>(`/admin/zones/${id}`, { method: 'DELETE' }),
    onSuccess: () => invalidateZones(queryClient),
  })
}
