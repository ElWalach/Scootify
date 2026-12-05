import type { RentalQuery, RentalSort, RentalStatus } from '../../../api/admin/rentals'

export const PAGE_SIZE = 20
const MAX_QUERY_LENGTH = 100

/** Status chips in design order; `value` `undefined` means "all statuses". */
export const STATUS_FILTERS: { value: RentalStatus | undefined; label: string }[] = [
  { value: undefined, label: 'Wszystkie' },
  { value: 'aktywny', label: 'Aktywne' },
  { value: 'zakonczony', label: 'Zakończone' },
  { value: 'nieoplacony', label: 'Nieopłacone' },
  { value: 'anulowany', label: 'Anulowane' },
]

const SORTS: RentalSort[] = ['rozpoczecie', '-rozpoczecie', 'koszt', '-koszt', 'czas', '-czas']

/** The API's default ordering (`sort` absent). */
export const DEFAULT_SORT: RentalSort = '-rozpoczecie'

/** Filters as kept in the URL: every field is valid, absent means "not filtered" / default. */
export type RentalFilters = Omit<RentalQuery, 'strona' | 'liczba'> & { strona: number }

function isStatus(value: string): value is RentalStatus {
  return STATUS_FILTERS.some((filter) => filter.value === value)
}

function isSort(value: string): value is RentalSort {
  return (SORTS as string[]).includes(value)
}

/** `YYYY-MM-DD` that is a real calendar date (rejects e.g. `2026-02-30`). */
export function isIsoDate(value: string): boolean {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value)
  if (!match) return false
  const [year, month, day] = [Number(match[1]), Number(match[2]), Number(match[3])]
  const date = new Date(Date.UTC(year, month - 1, day))
  return (
    date.getUTCFullYear() === year && date.getUTCMonth() === month - 1 && date.getUTCDate() === day
  )
}

/**
 * Reads the filters from the URL. Unknown or malformed values are dropped instead of being sent,
 * so a hand-edited URL never produces a 400 from the API.
 */
export function parseRentalFilters(params: URLSearchParams): RentalFilters {
  const status = params.get('status')
  const sort = params.get('sort')
  const od = params.get('od')
  const doTo = params.get('do')
  const q = (params.get('q') ?? '').trim().slice(0, MAX_QUERY_LENGTH)
  const strona = Number(params.get('strona'))

  return {
    status: status && isStatus(status) ? status : undefined,
    q: q || undefined,
    od: od && isIsoDate(od) ? od : undefined,
    do: doTo && isIsoDate(doTo) ? doTo : undefined,
    sort: sort && isSort(sort) ? sort : undefined,
    strona: Number.isInteger(strona) && strona >= 1 ? strona : 1,
  }
}

/** Inverse of `parseRentalFilters`; defaults are left out so the URL stays short. */
export function toRentalSearchParams(filters: RentalFilters): URLSearchParams {
  const params = new URLSearchParams()
  if (filters.status) params.set('status', filters.status)
  if (filters.q) params.set('q', filters.q)
  if (filters.od) params.set('od', filters.od)
  if (filters.do) params.set('do', filters.do)
  if (filters.sort) params.set('sort', filters.sort)
  if (filters.strona > 1) params.set('strona', String(filters.strona))
  return params
}

/** A range whose start is after its end; the API rejects it with 400. */
export function isRangeInverted({ od, do: doTo }: RentalFilters): boolean {
  return Boolean(od && doTo && od > doTo)
}

/** Header click: first click sorts descending, the next one flips to ascending. */
export function nextSort(current: RentalSort, field: 'rozpoczecie' | 'koszt' | 'czas'): RentalSort {
  return current === `-${field}` ? field : `-${field}`
}
