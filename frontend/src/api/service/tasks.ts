import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { Priority, ScooterStatus } from '../../components/ui'
import type { Zone } from '../../components/map/types'
import { apiFetch } from '../client'
import type { ReportCategory } from '../reports'
import type { Page } from '../types'

// ── DTOs (docs/api.md: "Service – tasks & map") ──

export type ServiceTaskType = 'bateria' | 'naprawa' | 'relokacja' | 'poza_strefa' | 'przeglad'
export type ServiceTaskStatus = 'otwarte' | 'w_toku' | 'wykonane' | 'anulowane'

/** Scooter as embedded in a task (`hulajnoga`, `hulajnogi[].hulajnoga`). */
export type ServiceTaskScooter = {
  id: number
  kodQr: string
  bateria: number
  szerokosc: number
  dlugosc: number
  status: ScooterStatus
}

export type ServiceTask = {
  id: number
  typ: ServiceTaskType
  priorytet: Priority
  status: ServiceTaskStatus
  /** The scooter; `null` for relocations. */
  hulajnoga: ServiceTaskScooter | null
  /** Relocations only, otherwise `[]`. */
  hulajnogi: { hulajnoga: ServiceTaskScooter; status: 'do_pobrania' | 'w_vanie' | 'dostarczona' }[]
  zgloszenie: { id: number; kategoria: ReportCategory } | null
  strefaDocelowa: { id: number; nazwa: string } | null
  przypisany: { id: number; imieNazwisko: string } | null
  /** Metres from the query point; `null` without `lat`/`lng`. */
  odleglosc: number | null
  notatka: string | null
  /** Local time `yyyy-MM-dd'T'HH:mm:ss`. */
  utworzono: string
  wykonano: string | null
}

export type ServiceTasksQuery = {
  status?: 'otwarte' | 'w_toku' | 'wykonane'
  typ?: ServiceTaskType
  moje?: boolean
  lat?: number
  lng?: number
  strona?: number
  liczba?: number
}

export type ServiceSummary = {
  /** Tasks of any type completed today. */
  wykonaneDzis: number
  /** Open tasks plus those completed today (the day's workload). */
  wszystkieDzis: number
  /** Open tasks per kind. */
  liczniki: { bateria: number; usterki: number; pozaStrefa: number; relokacja: number }
  /** Static shift configuration. */
  zmiana: { od: string; do: string; van: string }
}

/** Scooter that needs intervention; `powod` is its strongest reason (usterka > relokacja > poza_strefa > bateria). */
export type ServiceMapScooter = {
  id: number
  kodQr: string
  bateria: number
  szerokosc: number
  dlugosc: number
  status: ScooterStatus
  powod: 'bateria' | 'usterka' | 'poza_strefa' | 'relokacja'
}

export type ServiceMap = {
  hulajnogi: ServiceMapScooter[]
  strefy: Zone[]
}

// ── Keys ──

export const serviceTaskKeys = {
  all: ['service'] as const,
  tasks: (query: ServiceTasksQuery) => ['service', 'tasks', query] as const,
  summary: ['service', 'summary'] as const,
  map: ['service', 'map'] as const,
}

/** How often the operations map refreshes (spec S-1). */
export const SERVICE_MAP_POLL_MS = 10_000

// ── Queries ──

/** `GET /api/service/tasks` – open tasks by default; sorted by priority, then distance when a point is given. */
export function useServiceTasks(query: ServiceTasksQuery = {}) {
  return useQuery({
    queryKey: serviceTaskKeys.tasks(query),
    queryFn: ({ signal }) =>
      apiFetch<Page<ServiceTask>>('/service/tasks', { query: { ...query }, signal }),
    placeholderData: keepPreviousData,
  })
}

/** `GET /api/service/summary` – today's progress, open tasks per kind and the shift. */
export function useServiceSummary() {
  return useQuery({
    queryKey: serviceTaskKeys.summary,
    queryFn: ({ signal }) => apiFetch<ServiceSummary>('/service/summary', { signal }),
  })
}

/**
 * `GET /api/service/map` – scooters needing intervention and all zones. Polled every `SERVICE_MAP_POLL_MS`;
 * polling pauses while the tab is in the background.
 */
export function useServiceMap() {
  return useQuery({
    queryKey: serviceTaskKeys.map,
    queryFn: ({ signal }) => apiFetch<ServiceMap>('/service/map', { signal }),
    refetchInterval: SERVICE_MAP_POLL_MS,
    refetchIntervalInBackground: false,
  })
}

// ── Mutations ──

/**
 * `POST /api/service/tasks/{id}/start` – an open task becomes `w_toku` and is assigned to the caller.
 * Settled → every service query is refetched (lists, summary, map).
 */
export function useStartTask() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: number) =>
      apiFetch<ServiceTask>(`/service/tasks/${id}/start`, { method: 'POST' }),
    onSettled: () => queryClient.invalidateQueries({ queryKey: serviceTaskKeys.all }),
  })
}
