import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { Priority, ReportStatus } from '../../components/ui'
import { apiFetch } from '../client'
import type { ReportCategory } from '../reports'
import type { Page } from '../types'

// ── DTOs (docs/api.md: "Fault reports" staff view, "Service – on-site actions") ──

/** One row of `GET /api/reports` (staff listing). `zdjecie` is the URL `/api/uploads/{name}`. */
export type StaffReport = {
  id: number
  hulajnoga: { id: number; kodQr: string }
  kategoria: ReportCategory
  opis: string | null
  niezdatna: boolean
  priorytet: Priority
  status: ReportStatus
  zglaszajacy: { id: number; imieNazwisko: string }
  przypisany: { id: number; imieNazwisko: string } | null
  zdjecie: string | null
  utworzono: string
}

/** One entry of the status history returned by `GET /api/reports/{id}`. */
export type ReportHistoryEntry = {
  id: number
  zStatusu: ReportStatus | null
  naStatus: ReportStatus
  zmienil: { id: number; login: string } | null
  notatka: string | null
  zmieniono: string
}

/** `GET /api/reports/{id}` – the staff report plus its status history, oldest first. */
export type StaffReportDetail = StaffReport & { historia: ReportHistoryEntry[] }

/** Remote tests of a scooter (`POST /api/service/scooters/{id}/tests`). */
export type ScooterTest = 'sygnal' | 'swiatla' | 'blokada' | 'hamulec'

/** Result of one run: `wynik` is `ok` or `blad`. */
export type ScooterTestResult = {
  test: ScooterTest
  wynik: 'ok' | 'blad'
  komunikat: string
  wykonano: string
}

/** Entry of the diagnostic history (`Page<WpisDiagnostyki>`), newest first. */
export type DiagnosticEntry = {
  id: number
  test: ScooterTest
  wynik: 'ok' | 'blad'
  serwisant: { id: number; imieNazwisko: string } | null
  wykonano: string
}

/** Repair steps as sent to `PATCH /api/service/reports/{id}` (`przyjete` → `w_naprawie` → `naprawione`). */
export type RepairStatus = 'przyjete' | 'w_naprawie' | 'naprawione'

export type StaffReportsQuery = {
  status?: ReportStatus
  przypisany?: number
  liczba?: number
}

// ── Keys ──

export const repairKeys = {
  all: ['service'] as const,
  reports: (query: StaffReportsQuery) => ['service', 'repairs', 'reports', query] as const,
  report: (id: number) => ['service', 'repairs', 'report', id] as const,
  tests: (scooterId: number) => ['service', 'repairs', 'tests', scooterId] as const,
}

// ── Queries ──

/**
 * `GET /api/reports` (staff listing) – filtered by status and/or assignee id; newest first. Pass `enabled: false`
 * while the assignee id is still unknown: without `przypisany` the list would be every report.
 */
export function useStaffReports(query: StaffReportsQuery, enabled = true) {
  return useQuery({
    queryKey: repairKeys.reports(query),
    queryFn: ({ signal }) =>
      apiFetch<Page<StaffReport>>('/reports', { query: { ...query }, signal }),
    placeholderData: keepPreviousData,
    enabled,
  })
}

/** `GET /api/reports/{id}` – report detail with its status history. */
export function useStaffReport(id: number) {
  return useQuery({
    queryKey: repairKeys.report(id),
    queryFn: ({ signal }) => apiFetch<StaffReportDetail>(`/reports/${id}`, { signal }),
    enabled: Number.isInteger(id) && id > 0,
  })
}

/** `GET /api/service/scooters/{id}/tests` – diagnostic history, newest first (first page). */
export function useScooterTests(scooterId: number | undefined) {
  return useQuery({
    queryKey: repairKeys.tests(scooterId ?? 0),
    queryFn: ({ signal }) =>
      apiFetch<Page<DiagnosticEntry>>(`/service/scooters/${scooterId}/tests`, {
        query: { strona: 1, liczba: 20 },
        signal,
      }),
    enabled: scooterId !== undefined,
  })
}

// ── Mutations ──

/**
 * `POST /api/service/scooters/{id}/tests` – runs one remote test. Settled → the scooter's history is refetched.
 */
export function useRunScooterTest(scooterId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (test: ScooterTest) =>
      apiFetch<ScooterTestResult>(`/service/scooters/${scooterId}/tests`, {
        method: 'POST',
        body: { test },
      }),
    onSettled: () => queryClient.invalidateQueries({ queryKey: repairKeys.tests(scooterId) }),
  })
}

/**
 * `PATCH /api/service/reports/{id}` – one step of the repair. Settled → every service query is refetched
 * (report lists, report detail, scooter and tasks: finishing a repair closes its task and frees the scooter).
 */
export function useUpdateRepairStatus(reportId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: { status: RepairStatus; notatka?: string }) =>
      apiFetch<StaffReportDetail>(`/service/reports/${reportId}`, { method: 'PATCH', body }),
    onSettled: () => queryClient.invalidateQueries({ queryKey: repairKeys.all }),
  })
}
