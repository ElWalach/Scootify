import type { AdminReport } from '../../../api/admin/reports'
import { ApiError } from '../../../api/client'
import type { ReportStatus } from '../../../components/ui'
import { categoryLabel } from '../../client/reports/categories'

/** Board columns, left to right (`docs/api.md`, status machine). */
export const COLUMNS: { status: ReportStatus; label: string }[] = [
  { status: 'nowe', label: 'Nowe' },
  { status: 'przypisane', label: 'Przypisane' },
  { status: 'w_naprawie', label: 'W naprawie' },
  { status: 'rozwiazane', label: 'Rozwiązane' },
]

/** The one-click move offered on a card and in the details dialog. `nowe` moves by assigning a serwisant. */
export const QUICK_ACTIONS: Partial<Record<ReportStatus, { label: string; next: ReportStatus }>> = {
  przypisane: { label: 'W naprawie', next: 'w_naprawie' },
  w_naprawie: { label: 'Rozwiąż', next: 'rozwiazane' },
  rozwiazane: { label: 'Wznów', next: 'przypisane' },
}

/** Search (scooter code, category, description) and priority filter, applied client-side to the loaded cards. */
export function matchesFilter(report: AdminReport, search: string, priority: string): boolean {
  const q = search.trim().toLowerCase()
  if (priority && report.priorytet !== priority) return false
  if (!q) return true
  return [report.hulajnoga.kodQr, categoryLabel(report.kategoria), report.opis ?? ''].some((text) =>
    text.toLowerCase().includes(q),
  )
}

/** `12 min`, `2 h`, `wczoraj`, `14.11` – the age of a report on its card (design `admin-05`). */
export function formatAge(iso: string, now = new Date()): string {
  const then = new Date(iso)
  const minutes = Math.floor((now.getTime() - then.getTime()) / 60_000)
  if (minutes < 60) return `${Math.max(minutes, 1)} min`
  if (then.toDateString() === now.toDateString()) return `${Math.floor(minutes / 60)} h`
  const yesterday = new Date(now)
  yesterday.setDate(now.getDate() - 1)
  if (then.toDateString() === yesterday.toDateString()) return 'wczoraj'
  return then.toLocaleDateString('pl-PL', { day: '2-digit', month: '2-digit' })
}

/** Up to two initials for the assignee avatar: `Tomasz Wójcik` → `TW`. */
export const initials = (name: string) =>
  name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0].toUpperCase())
    .join('')

/** Message for a failed PATCH/POST: the server's Polish text when it is an API error. */
export const errorMessage = (error: unknown) =>
  error instanceof ApiError ? error.komunikat : 'Nie udało się zapisać zmian. Spróbuj ponownie.'
