import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { ReportStatus, Priority } from '../../components/ui'
import { apiFetch } from '../client'
import type { ReportCategory, ScooterRef } from '../reports'
import type { Page } from '../types'

// ── DTOs (docs/api.md: "Fault reports – staff listing / detail / PATCH", "Admin – service tasks") ──

export type AdminPerson = { id: number; imieNazwisko: string }

/** `GET /api/reports` item: names instead of ids; `zdjecie` is the served URL `/api/uploads/{name}`. */
export type AdminReport = {
  id: number
  hulajnoga: ScooterRef
  kategoria: ReportCategory
  opis: string | null
  niezdatna: boolean
  priorytet: Priority
  status: ReportStatus
  zglaszajacy: AdminPerson
  przypisany: AdminPerson | null
  zdjecie: string | null
  utworzono: string
}

export type ReportHistoryEntry = {
  id: number
  zStatusu: ReportStatus | null
  naStatus: ReportStatus
  zmienil: { id: number; login: string } | null
  notatka: string | null
  zmieniono: string
}

/** `GET /api/reports/{id}`: the listed fields plus the status history, oldest first. */
export type AdminReportDetail = AdminReport & { historia: ReportHistoryEntry[] }

/** `PATCH /api/admin/reports/{id}` body: at least one field; `null` is refused by the server. */
export type ReportUpdate = {
  przypisanyId?: number
  priorytet?: Priority
  status?: ReportStatus
  notatka?: string
}

export type ServiceStaff = {
  id: number
  imieNazwisko: string
  otwarteZadania: number
  otwarteZgloszenia: number
}

export type TaskType = 'bateria' | 'naprawa' | 'relokacja' | 'poza_strefa' | 'przeglad'

/** `POST /api/admin/tasks` body. `naprawa` is refused (repair tasks come from reports). */
export type CreateTaskRequest = {
  typ: Exclude<TaskType, 'naprawa'>
  priorytet: Priority
  /** Required for every type except `relokacja`. */
  hulajnogaId?: number
  /** `relokacja` only: 1–50 distinct scooter ids. */
  hulajnogaIds?: number[]
  /** `relokacja` only. */
  strefaDocelowaId?: number
  przypisanyId?: number
  notatka?: string
}

export type AdminTask = {
  id: number
  typ: TaskType
  status: 'otwarte' | 'w_toku' | 'wykonane' | 'anulowane'
  priorytet: Priority
  notatka: string | null
  utworzono: string
  wykonano: string | null
  zgloszenieId: number | null
  hulajnoga: ScooterRef | null
  strefaDocelowa: { id: number; nazwa: string } | null
  przypisany: AdminPerson | null
  hulajnogi: { hulajnoga: ScooterRef; status: 'do_pobrania' | 'w_vanie' | 'dostarczona' }[]
}

// ── Keys ──

/** Admin board keys: one list per column (`GET /api/reports?status=`), one detail per report. */
export const adminReportKeys = {
  all: ['admin', 'reports'] as const,
  column: (status: ReportStatus) => ['admin', 'reports', 'column', status] as const,
  detail: (id: number) => ['admin', 'reports', 'detail', id] as const,
}

export const serviceStaffKey = ['admin', 'service-staff'] as const

/** Largest page the API accepts (`liczba` ≤ 100). Each board column loads its newest reports up to this size. */
export const BOARD_PAGE_SIZE = 100

// ── Queries ──

/** `GET /api/reports?status=…` – one board column, newest first. `razem` is the full count of that status. */
export function useReports(status: ReportStatus) {
  return useQuery({
    queryKey: adminReportKeys.column(status),
    queryFn: ({ signal }) =>
      apiFetch<Page<AdminReport>>('/reports', {
        query: { status, liczba: BOARD_PAGE_SIZE },
        signal,
      }),
  })
}

/** `GET /api/reports/{id}` – detail with history. Mount it only while the details dialog is open. */
export function useReport(id: number) {
  return useQuery({
    queryKey: adminReportKeys.detail(id),
    queryFn: ({ signal }) => apiFetch<AdminReportDetail>(`/reports/${id}`, { signal }),
  })
}

/** `GET /api/admin/service-staff` – active serwisanci for the assignment selects. */
export function useServiceStaff() {
  return useQuery({
    queryKey: serviceStaffKey,
    queryFn: ({ signal }) =>
      apiFetch<Page<ServiceStaff>>('/admin/service-staff', { query: { liczba: 100 }, signal }),
  })
}

// ── Mutations ──

/**
 * Client-side mirror of what a successful PATCH does to a listed report (only the fields the board shows).
 * `assignee` is the new assignee's name when it is known from the staff cache.
 */
export function applyReportUpdate<T extends AdminReport>(
  report: T,
  update: ReportUpdate,
  assignee?: AdminPerson,
): T {
  const przypisany =
    update.przypisanyId === undefined
      ? report.przypisany
      : { id: update.przypisanyId, imieNazwisko: assignee?.imieNazwisko ?? '' }
  return {
    ...report,
    przypisany,
    priorytet: update.priorytet ?? report.priorytet,
    status: update.status ?? report.status,
  }
}

const byNewest = (a: AdminReport, b: AdminReport) => b.utworzono.localeCompare(a.utworzono)

/** Moves (or replaces, or removes) one report in one column page, keeping `razem` in step. */
function placeInColumn(page: Page<AdminReport>, report: AdminReport, belongs: boolean) {
  const had = page.elementy.some((r) => r.id === report.id)
  if (!had && !belongs) return page
  const others = page.elementy.filter((r) => r.id !== report.id)
  const elementy = belongs ? [report, ...others].sort(byNewest) : others
  const razem = page.razem + (belongs && !had ? 1 : 0) - (had && !belongs ? 1 : 0)
  return { ...page, elementy, razem }
}

/**
 * `PATCH /api/admin/reports/{id}` – assign, priority, status. Optimistic: the card (and its column) and the
 * detail move at once; on error every touched cache is restored. Settled → refetch board, detail and staff counts.
 */
export function useUpdateReport() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, body }: { id: number; body: ReportUpdate }) =>
      apiFetch<AdminReportDetail>(`/admin/reports/${id}`, { method: 'PATCH', body }),
    onMutate: async ({ id, body }) => {
      await queryClient.cancelQueries({ queryKey: adminReportKeys.all })
      const snapshot = queryClient.getQueriesData({ queryKey: adminReportKeys.all })
      const staff = queryClient.getQueryData<Page<ServiceStaff>>(serviceStaffKey)
      const assignee = staff?.elementy.find((s) => s.id === body.przypisanyId)

      const statuses: ReportStatus[] = ['nowe', 'przypisane', 'w_naprawie', 'rozwiazane']
      const pages = statuses.map((status) => ({
        status,
        page: queryClient.getQueryData<Page<AdminReport>>(adminReportKeys.column(status)),
      }))
      const current = pages.flatMap((p) => p.page?.elementy ?? []).find((r) => r.id === id)
      if (current) {
        const next = applyReportUpdate(current, body, assignee)
        for (const { status, page } of pages) {
          if (!page) continue
          queryClient.setQueryData<Page<AdminReport>>(
            adminReportKeys.column(status),
            placeInColumn(page, next, next.status === status),
          )
        }
      }
      queryClient.setQueryData<AdminReportDetail>(adminReportKeys.detail(id), (old) =>
        old ? applyReportUpdate(old, body, assignee) : old,
      )
      return { snapshot }
    },
    onError: (_error, _vars, context) => {
      for (const [key, data] of context?.snapshot ?? []) queryClient.setQueryData(key, data)
    },
    onSettled: () =>
      Promise.all([
        queryClient.invalidateQueries({ queryKey: adminReportKeys.all }),
        queryClient.invalidateQueries({ queryKey: serviceStaffKey }),
      ]),
  })
}

/** `POST /api/admin/tasks` – manual service task (201 + `AdminTask`). Refreshes the staff workload counts. */
export function useCreateTask() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: CreateTaskRequest) =>
      apiFetch<AdminTask>('/admin/tasks', { method: 'POST', body }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: serviceStaffKey }),
  })
}
