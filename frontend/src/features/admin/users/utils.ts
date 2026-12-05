import { ApiError } from '../../../api/client'
import { formatPLN } from '../../../lib/format'
import type { Rola } from '../../../api/types'
import type { AdminUser } from '../../../api/admin/users'

export const ROLE_LABEL: Record<Rola, string> = {
  klient: 'Klient',
  serwisant: 'Serwisant',
  administrator: 'Administrator',
}

/** Two-letter avatar text: first letters of the first and the last word, e.g. "Jan Kowalski" → "JK". */
export function initials(name: string | null): string {
  const words = (name ?? '').trim().split(/\s+/).filter(Boolean)
  if (words.length === 0) return '?'
  const first = words[0][0]
  const last = words.length > 1 ? words[words.length - 1][0] : ''
  return `${first}${last}`.toLocaleUpperCase('pl-PL')
}

/** Name shown in the UI; falls back to the login for stage-1 accounts without a profile. */
export const displayName = (user: Pick<AdminUser, 'imieNazwisko' | 'login'>) =>
  user.imieNazwisko ?? user.login

/** Balance with the typographic minus of the design: `−21,28 zł` (formatPLN gives an ASCII hyphen). */
export const formatBalance = (amount: number) =>
  amount < 0 ? `−${formatPLN(-amount)}` : formatPLN(amount)

const integer = new Intl.NumberFormat('pl-PL', { useGrouping: 'always' })

/** `8412` → `"8 412"` (no-break space, pl-PL). */
export const formatInt = (value: number) => integer.format(value)

/** Range label of the paged footer: `"Pokazano 1–7 z 8 412 użytkowników"`. */
export function pageSummary(strona: number, liczba: number, razem: number): string {
  const from = razem === 0 ? 0 : (strona - 1) * liczba + 1
  const to = Math.min(strona * liczba, razem)
  return `Pokazano ${formatInt(from)}–${formatInt(to)} z ${formatInt(razem)} użytkowników`
}

export type UserActionKind = 'block' | 'role' | 'delete'

/** A row action waiting for confirmation (the dialog is open while this is set). */
export type UserAction = { kind: UserActionKind; user: AdminUser }

/** Text of the API error to show, or a generic message for network failures. */
export const errorMessage = (error: unknown) =>
  error instanceof ApiError ? error.komunikat : 'Nie udało się wykonać operacji. Spróbuj ponownie.'
