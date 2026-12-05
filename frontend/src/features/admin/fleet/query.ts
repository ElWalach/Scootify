import { FLEET_STATUSES } from '../../../api/admin/fleet'
import type { AdminScooterQuery, FleetSort } from '../../../api/admin/fleet'
import type { ScooterStatus } from '../../../components/ui'

/** Rows per page of the admin list (docs/api.md: `liczba` default 20, max 100). */
export const PAGE_SIZE = 20

const SORTS: FleetSort[] = ['id', 'kodQr', 'bateria', '-bateria']
const SEARCH_MAX = 50

/** Filters of `/admin/flota`, kept in the URL (`?q=&status=&model=&strefa=&sort=&strona=`). */
export type FleetFilters = {
  q: string
  status?: ScooterStatus
  model?: number
  strefa?: number
  sort: FleetSort
  strona: number
}

const positiveInt = (raw: string | null): number | undefined =>
  raw && /^\d+$/.test(raw) && Number(raw) > 0 ? Number(raw) : undefined

/** Unknown or malformed params fall back to the defaults instead of failing. */
export function readFleetFilters(params: URLSearchParams): FleetFilters {
  return {
    q: (params.get('q') ?? '').trim().slice(0, SEARCH_MAX),
    status: FLEET_STATUSES.find((s) => s === params.get('status')),
    model: positiveInt(params.get('model')),
    strefa: positiveInt(params.get('strefa')),
    sort: SORTS.find((s) => s === params.get('sort')) ?? 'id',
    strona: positiveInt(params.get('strona')) ?? 1,
  }
}

/** Only non-default values are written, so the default view has a clean URL. */
export function writeFleetFilters(filters: FleetFilters): URLSearchParams {
  const params = new URLSearchParams()
  if (filters.q) params.set('q', filters.q)
  if (filters.status) params.set('status', filters.status)
  if (filters.model) params.set('model', String(filters.model))
  if (filters.strefa) params.set('strefa', String(filters.strefa))
  if (filters.sort !== 'id') params.set('sort', filters.sort)
  if (filters.strona > 1) params.set('strona', String(filters.strona))
  return params
}

export function toScooterQuery(filters: FleetFilters): AdminScooterQuery {
  return {
    q: filters.q || undefined,
    status: filters.status,
    model: filters.model,
    strefa: filters.strefa,
    sort: filters.sort,
    strona: filters.strona,
    liczba: PAGE_SIZE,
  }
}

export const hasFleetFilters = (f: FleetFilters) => Boolean(f.q || f.status || f.model || f.strefa)

const countFormatter = new Intl.NumberFormat('pl-PL', { useGrouping: 'always' })

/** `1186` → `"1 186"` (no-break space, as in the design). */
export const formatCount = (n: number) => countFormatter.format(n)

/** Polish plural: `plural(1, ['pojazd','pojazdy','pojazdów'])` → `'pojazd'`; `plural(3, …)` → `'pojazdy'`. */
export function plural(n: number, [one, few, many]: [string, string, string]): string {
  if (n === 1) return one
  const mod10 = n % 10
  const mod100 = n % 100
  return mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14) ? few : many
}
