import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { Priority, ReportStatus, ScooterStatus } from '../../components/ui'
import { apiFetch } from '../client'
import type { ReportCategory } from '../reports'
import { serviceTaskKeys } from './tasks'
import type { ServiceTask } from './tasks'

// ── DTOs (docs/api.md: "Service – on-site actions") ──

/** Unresolved fault report of a scooter (`zgloszenia`); `przypisany` is `null` when nobody holds it. */
export type ScooterReport = {
  id: number
  kategoria: ReportCategory
  opis: string
  priorytet: Priority
  status: ReportStatus
  niezdatna: boolean
  przypisany: { id: number; imieNazwisko: string } | null
  utworzono: string
}

/** `ScooterDetail` returned by `by-code`, `battery-swap` and `pickup`. */
export type ScooterDetail = {
  id: number
  kodQr: string
  status: ScooterStatus
  bateria: number
  szerokosc: number
  dlugosc: number
  model: { id: number; producent: string; nazwa: string } | null
  strefa: { id: number; nazwa: string } | null
  /** Open tasks of the scooter (`otwarte`, `w_toku`), same shape as the task list. */
  zadania: ServiceTask[]
  zgloszenia: ScooterReport[]
}

// ── Keys ──

/** Under the `service` prefix, so `serviceTaskKeys.all` invalidation refreshes scooter lookups too. */
export const serviceScooterKeys = {
  byCode: (kodQr: string) => ['service', 'scooter', 'by-code', kodQr] as const,
}

// ── Queries ──

/**
 * `GET /api/service/scooters/by-code/{kodQr}` – looked up after a scan or a manual entry. Disabled while there is no
 * code. No retries: a 404 (unknown code) is an answer, not a glitch.
 */
export function useScooterByCode(kodQr: string | null) {
  return useQuery({
    queryKey: serviceScooterKeys.byCode(kodQr ?? ''),
    queryFn: ({ signal }) =>
      apiFetch<ScooterDetail>(`/service/scooters/by-code/${encodeURIComponent(kodQr ?? '')}`, {
        signal,
      }),
    enabled: Boolean(kodQr),
    retry: false,
  })
}

// ── Mutations ──

/**
 * Shared settle step of the on-site actions: the answer replaces the cached scooter, and every service query
 * (tasks, summary, map) is refetched because the action may close tasks or change the map.
 */
function useScooterAction(path: (id: number) => string) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => apiFetch<ScooterDetail>(path(id), { method: 'POST' }),
    onSuccess: (detail) => {
      queryClient.setQueryData(serviceScooterKeys.byCode(detail.kodQr), detail)
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: serviceTaskKeys.all }),
  })
}

/**
 * `POST /api/service/scooters/{id}/battery-swap` – battery 100 %, open battery tasks closed.
 * Errors: 404, 409 KONFLIKT (the scooter is in a ride).
 */
export function useBatterySwap() {
  return useScooterAction((id) => `/service/scooters/${id}/battery-swap`)
}

/**
 * `POST /api/service/scooters/{id}/pickup` – the scooter goes to the workshop (`w_serwisie`).
 * Errors: 404, 409 KONFLIKT (in a ride, or a status that cannot go to the workshop).
 */
export function usePickup() {
  return useScooterAction((id) => `/service/scooters/${id}/pickup`)
}
