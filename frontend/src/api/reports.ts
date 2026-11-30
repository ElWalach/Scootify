import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { apiFetch, apiUpload } from './client'
import type { Priority, ReportStatus } from '../components/ui'
import type { Page } from './types'

// ── DTOs (docs/api.md: "Fault reports") ──
export type ReportCategory = 'bateria' | 'hamulec' | 'opona' | 'oswietlenie' | 'kod_qr' | 'inne'

export type ScooterRef = { id: number; kodQr: string }

export type Report = {
  id: number
  hulajnoga: ScooterRef
  kategoria: ReportCategory
  opis: string | null
  niezdatna: boolean
  priorytet: Priority
  status: ReportStatus
  /** Stored file name; the image is served at `/api/uploads/{zdjecie}`. */
  zdjecie: string | null
  utworzono: string
}

/** Identify the scooter by `hulajnogaId` or `kodQr` (at least one). */
export type CreateReportRequest = {
  hulajnogaId?: number
  kodQr?: string
  kategoria: ReportCategory
  opis?: string
  niezdatna?: boolean
}

export const reportKeys = {
  mine: (strona: number, liczba: number) => ['me', 'reports', strona, liczba] as const,
  allMine: ['me', 'reports'] as const,
  lastScooter: ['me', 'last-scooter'] as const,
}

/** `POST /api/reports` – refreshes "my reports". */
export function useCreateReport() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: CreateReportRequest) =>
      apiFetch<Report>('/reports', { method: 'POST', body }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: reportKeys.allMine }),
  })
}

/** `POST /api/reports/{id}/photo` (multipart, field `zdjecie`; JPEG/PNG ≤ 5 MB). */
export function useUploadReportPhoto() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, file }: { id: number; file: File }) => {
      const form = new FormData()
      form.append('zdjecie', file)
      return apiUpload<Report>(`/reports/${id}/photo`, form)
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: reportKeys.allMine }),
  })
}

/** `GET /api/me/reports` – own reports, newest first. */
export function useMyReports(strona = 1, liczba = 20) {
  return useQuery({
    queryKey: reportKeys.mine(strona, liczba),
    queryFn: ({ signal }) =>
      apiFetch<Page<Report>>('/me/reports', { query: { strona, liczba }, signal }),
    placeholderData: keepPreviousData,
  })
}

/** `GET /api/me/last-scooter` – scooter of the latest ride, `null` (HTTP 204) if the user never rode. */
export function useLastScooter(enabled = true) {
  return useQuery({
    queryKey: reportKeys.lastScooter,
    queryFn: async ({ signal }) =>
      (await apiFetch<ScooterRef | undefined>('/me/last-scooter', { signal })) ?? null,
    enabled,
  })
}
