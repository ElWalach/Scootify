import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { QueryClient } from '@tanstack/react-query'
import { catalogKeys } from '../catalog'
import { apiFetch } from '../client'
import type { PricingType } from '../types'

// ── DTOs (docs/api.md: "Admin – pricing & zones", "Pricing – /api/admin/pricing") ──

/** One tariff as the admin sees it: inactive entries included, `kolejnosc` is the display order. */
export type AdminPricing = {
  id: number
  nazwa: string
  typ: PricingType
  /** PLN; for `minutowy` the price per minute. */
  cena: number
  oplataOdblokowanie: number
  /** `pakiet` only, otherwise `null`. */
  minuty: number | null
  /** `pakiet` and `abonament` only, otherwise `null`. */
  waznoscDni: number | null
  opis: string | null
  cechy: string[]
  wyrozniony: boolean
  aktywny: boolean
  kolejnosc: number
}

/** Body of `POST` / `PUT /api/admin/pricing` (the server applies defaults to omitted optional fields). */
export type PricingBody = Omit<AdminPricing, 'id'>

export const adminPricingKeys = {
  all: ['admin', 'pricing'] as const,
}

/** `GET /api/admin/pricing` → all entries (inactive too), ordered by `kolejnosc`, `id`. */
export function useAdminPricing() {
  return useQuery({
    queryKey: adminPricingKeys.all,
    queryFn: ({ signal }) => apiFetch<AdminPricing[]>('/admin/pricing', { signal }),
  })
}

/** Writes change the public `GET /api/pricing` too, so both lists are invalidated. */
function invalidatePricing(queryClient: QueryClient) {
  return Promise.all([
    queryClient.invalidateQueries({ queryKey: adminPricingKeys.all }),
    queryClient.invalidateQueries({ queryKey: catalogKeys.pricing }),
  ])
}

/**
 * Create (`id` omitted → `POST`, 201) or full update (`id` given → `PUT`, 200).
 * Errors: 400 WALIDACJA (`pola`), 409 KONFLIKT (`pola.aktywny` / `pola.typ`), 404 NIE_ZNALEZIONO.
 */
export function useSavePricing() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, body }: { id?: number; body: PricingBody }) =>
      id === undefined
        ? apiFetch<AdminPricing>('/admin/pricing', { method: 'POST', body })
        : apiFetch<AdminPricing>(`/admin/pricing/${id}`, { method: 'PUT', body }),
    onSuccess: () => invalidatePricing(queryClient),
  })
}

/**
 * `PATCH /api/admin/pricing/{id}` `{ aktywny }` → the entry. Deactivating the last active `minutowy` tariff is
 * refused with 409 KONFLIKT (`pola.aktywny`).
 */
export function useSetPricingActive() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, aktywny }: { id: number; aktywny: boolean }) =>
      apiFetch<AdminPricing>(`/admin/pricing/${id}`, { method: 'PATCH', body: { aktywny } }),
    onSuccess: () => invalidatePricing(queryClient),
  })
}
