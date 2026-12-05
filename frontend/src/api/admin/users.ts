import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { apiFetch } from '../client'
import type { Page, Rola } from '../types'

/** Admin user management (docs/api.md "Admin – users"). Every endpoint needs the `administrator` role. */

// ── DTOs ──

/** `AdminUser`: the `User` fields plus ride statistics. Passwords are never returned. */
export type AdminUser = {
  id: number
  login: string
  imieNazwisko: string | null
  email: string | null
  telefon: string | null
  rola: Rola
  saldo: number
  zablokowany: boolean
  utworzono: string | null
  liczbaPrzejazdow: number
  /** Start of the latest ride, `null` if the user never rode. */
  ostatniPrzejazd: string | null
}

export type AdminRideStatus = 'aktywny' | 'wstrzymany' | 'zakonczony' | 'nieoplacony' | 'anulowany'

export type AdminRide = {
  id: number
  rozpoczecie: string
  zakonczenie: string | null
  status: AdminRideStatus
  koszt: number
  hulajnoga: { id: number; kodQr: string }
}

/** `GET /api/admin/users/{id}`: the `AdminUser` plus the last 10 rides and transaction totals. */
export type AdminUserDetail = AdminUser & {
  przejazdy: AdminRide[]
  transakcje: { liczba: number; suma: number; ostatnia: string | null }
}

/** Query params of `GET /api/admin/users` (all optional). */
export type AdminUserQuery = {
  q?: string
  rola?: Rola
  zablokowany?: boolean
  strona?: number
  liczba?: number
}

/** `POST /api/admin/users` body (same rules as registration; balance 0). */
export type AdminUserCreate = {
  imieNazwisko: string
  email: string
  telefon: string
  haslo: string
  rola: Rola
}

/** `PATCH /api/admin/users/{id}` body: at least one field. */
export type AdminUserPatch = { zablokowany?: boolean; rola?: Rola }

export const adminUserKeys = {
  all: ['admin', 'users'] as const,
  list: (query: AdminUserQuery) => ['admin', 'users', 'list', query] as const,
  detail: (id: number) => ['admin', 'users', 'detail', id] as const,
}

// ── Queries ──

/** `GET /api/admin/users` – paged, ordered by id. Keeps the previous page on screen while the next loads. */
export function useAdminUsers(query: AdminUserQuery) {
  return useQuery({
    queryKey: adminUserKeys.list(query),
    queryFn: ({ signal }) => apiFetch<Page<AdminUser>>('/admin/users', { query, signal }),
    placeholderData: keepPreviousData,
  })
}

/** `GET /api/admin/users/{id}` – runs only while `id` is set (the detail dialog is open). */
export function useAdminUser(id: number | null) {
  return useQuery({
    queryKey: adminUserKeys.detail(id ?? 0),
    queryFn: ({ signal }) => apiFetch<AdminUserDetail>(`/admin/users/${id}`, { signal }),
    enabled: id !== null,
  })
}

// ── Mutations ──

/** Every write can change what the lists and details show, so all admin user caches are refetched. */
function useInvalidateAdminUsers() {
  const queryClient = useQueryClient()
  return () => queryClient.invalidateQueries({ queryKey: adminUserKeys.all })
}

/** `PATCH /api/admin/users/{id}` → `AdminUser`. Errors: 409 OPERACJA_NA_SOBIE, 409 KONFLIKT, 404. */
export function useUpdateAdminUser() {
  const invalidate = useInvalidateAdminUsers()
  return useMutation({
    mutationFn: ({ id, body }: { id: number; body: AdminUserPatch }) =>
      apiFetch<AdminUser>(`/admin/users/${id}`, { method: 'PATCH', body }),
    onSuccess: invalidate,
  })
}

/** `POST /api/admin/users` → `AdminUser` (201). Errors: 400 WALIDACJA (`pola`), 409 KONFLIKT (`pola.email`). */
export function useCreateAdminUser() {
  const invalidate = useInvalidateAdminUsers()
  return useMutation({
    mutationFn: (body: AdminUserCreate) =>
      apiFetch<AdminUser>('/admin/users', { method: 'POST', body }),
    onSuccess: invalidate,
  })
}

/**
 * `DELETE /api/admin/users/{id}` (204). Errors: 409 OPERACJA_NA_SOBIE, 409 KONFLIKT (the account has history:
 * the message tells to block it instead), 404.
 */
export function useDeleteAdminUser() {
  const invalidate = useInvalidateAdminUsers()
  return useMutation({
    mutationFn: (id: number) => apiFetch<void>(`/admin/users/${id}`, { method: 'DELETE' }),
    onSuccess: invalidate,
  })
}
