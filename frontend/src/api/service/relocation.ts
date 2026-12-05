import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { apiFetch, apiUpload } from '../client'
import type { ServiceTask, ServiceTaskScooter } from './tasks'
import { serviceTaskKeys } from './tasks'

// ── DTOs (docs/api.md: "Service – relocation") ──

export type RelocationVehicleStatus = 'do_pobrania' | 'w_vanie' | 'dostarczona'

export type RelocationVehicle = {
  hulajnoga: ServiceTaskScooter
  status: RelocationVehicleStatus
  /** URL of the control photo (`/api/uploads/{name}`), `null` until delivered. */
  zdjecie: string | null
}

/** Target zone; `wielokat` and `srodek` are `[lat, lng]`. */
export type RelocationZone = {
  id: number
  nazwa: string
  wielokat: [number, number][]
  srodek: [number, number] | null
}

export type ChecklistKey = 'nie_blokuje_chodnika' | 'stoi_pionowo' | 'w_strefie'

export type RelocationChecklistItem = { klucz: ChecklistKey; opis: string }

export type RelocationView = {
  zadanie: ServiceTask
  /** `null` when the zone no longer exists. */
  strefaDocelowa: RelocationZone | null
  pojazdy: RelocationVehicle[]
  checklista: RelocationChecklistItem[]
}

export type DeliverVehicleRequest = {
  zdjecie: File
  szerokosc: number
  dlugosc: number
  checklista: ChecklistKey[]
}

// ── Keys ──

export const relocationKeys = {
  detail: (taskId: number) => ['service', 'relocation', taskId] as const,
}

// ── Queries ──

/** `GET /api/service/relocations/{taskId}` – the task, its target zone, vehicles and the delivery checklist. */
export function useRelocation(taskId: number) {
  return useQuery({
    queryKey: relocationKeys.detail(taskId),
    queryFn: ({ signal }) => apiFetch<RelocationView>(`/service/relocations/${taskId}`, { signal }),
  })
}

// ── Mutations ──

/**
 * Settled → the relocation view and every other service query are refetched (lists, summary, map). The fresh view
 * from the response is written into the cache first, so the screen updates without waiting for the refetch.
 */
function useRelocationAction<V>(taskId: number, run: (variables: V) => Promise<RelocationView>) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: run,
    onSuccess: (view) => {
      queryClient.setQueryData(relocationKeys.detail(taskId), view)
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: serviceTaskKeys.all }),
  })
}

/** `POST /api/service/relocations/{taskId}/vehicles/{scooterId}/pickup` – the vehicle goes into the van. */
export function usePickupVehicle(taskId: number) {
  return useRelocationAction(taskId, (scooterId: number) =>
    apiFetch<RelocationView>(`/service/relocations/${taskId}/vehicles/${scooterId}/pickup`, {
      method: 'POST',
    }),
  )
}

/**
 * `POST /api/service/relocations/{taskId}/vehicles/{scooterId}/deliver` – multipart: control photo (`zdjecie`),
 * GPS point (`szerokosc`, `dlugosc`) and the checklist as a JSON array (`checklista`).
 */
export function useDeliverVehicle(taskId: number) {
  return useRelocationAction(
    taskId,
    ({ scooterId, ...body }: DeliverVehicleRequest & { scooterId: number }) => {
      const form = new FormData()
      form.append('zdjecie', body.zdjecie)
      form.append('szerokosc', String(body.szerokosc))
      form.append('dlugosc', String(body.dlugosc))
      form.append('checklista', JSON.stringify(body.checklista))
      return apiUpload<RelocationView>(
        `/service/relocations/${taskId}/vehicles/${scooterId}/deliver`,
        form,
      )
    },
  )
}
