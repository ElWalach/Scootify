import type { ApiErrorBody } from './types'

export class ApiError extends Error {
  readonly status: number
  readonly kod: string
  readonly komunikat: string
  readonly pola: Record<string, string>

  constructor(status: number, kod: string, komunikat: string, pola: Record<string, string> = {}) {
    super(komunikat)
    this.name = 'ApiError'
    this.status = status
    this.kod = kod
    this.komunikat = komunikat
    this.pola = pola
  }
}

type QueryValue = string | number | boolean | null | undefined

export type ApiFetchOptions = {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE'
  body?: unknown
  query?: Record<string, QueryValue>
  signal?: AbortSignal
}

const GENERIC_ERROR = 'Coś poszło nie tak. Spróbuj ponownie.'

/**
 * URL of a backend endpoint (`path` is relative to `/api`, e.g. `/admin/rentals.csv`). The app's base path is
 * prepended: `/api/...` in dev, `/scootify/api/...` when the SPA is served from the WAR (`BASE_URL`, see vite.config.ts).
 */
export function apiUrl(path: string): string {
  const base = import.meta.env.BASE_URL.replace(/\/$/, '')
  return `${base}/api${path.startsWith('/') ? path : `/${path}`}`
}

function buildUrl(path: string, query?: ApiFetchOptions['query']): string {
  const params = new URLSearchParams()
  for (const [key, value] of Object.entries(query ?? {})) {
    if (value !== undefined && value !== null) params.set(key, String(value))
  }
  const qs = params.toString()
  return `${apiUrl(path)}${qs ? `?${qs}` : ''}`
}

/**
 * Use this for every URL the API hands you (photos, exports, …) before rendering it. Backend URLs are root-relative
 * (`/api/uploads/x.jpg`), which would skip the WAR's `/scootify/` base path, so a `/api/...` value is re-based with
 * `apiUrl`. Any other value (`null`, an absolute URL) is returned unchanged.
 */
export function resolveApiUrl(url: string | null): string | null {
  if (url === null) return null
  return url.startsWith('/api/') ? apiUrl(url.slice('/api'.length)) : url
}

async function toApiError(res: Response): Promise<ApiError> {
  try {
    const { blad } = (await res.json()) as Partial<ApiErrorBody>
    if (blad && typeof blad.kod === 'string') {
      return new ApiError(res.status, blad.kod, blad.komunikat ?? GENERIC_ERROR, blad.pola ?? {})
    }
  } catch {
    // body is not the error envelope (e.g. proxy error page) – fall through
  }
  return new ApiError(res.status, 'BLAD_SERWERA', GENERIC_ERROR)
}

async function send<T>(url: string, init: RequestInit): Promise<T> {
  let res: Response
  try {
    res = await fetch(url, { ...init, credentials: 'include' })
  } catch (error) {
    if (error instanceof DOMException && error.name === 'AbortError') throw error
    throw new ApiError(
      0,
      'SIEC',
      'Brak połączenia z serwerem. Sprawdź internet i spróbuj ponownie.',
    )
  }

  if (!res.ok) throw await toApiError(res)
  if (res.status === 204) return undefined as T
  return (await res.json()) as T
}

/** Typed `fetch` wrapper for `/api/*`: session cookie, CSRF header, JSON body, `ApiError` on failure. */
export async function apiFetch<T>(path: string, options: ApiFetchOptions = {}): Promise<T> {
  const { method = 'GET', body, query, signal } = options
  const headers: Record<string, string> = { Accept: 'application/json' }
  if (method !== 'GET') {
    headers['X-Requested-With'] = 'XMLHttpRequest'
    headers['Content-Type'] = 'application/json'
  }
  return send<T>(buildUrl(path, query), {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
    signal,
  })
}

/**
 * `multipart/form-data` upload (POST). Same CSRF header and error handling as `apiFetch`, but no `Content-Type`:
 * the browser sets it together with the multipart boundary.
 */
export function apiUpload<T>(path: string, formData: FormData, signal?: AbortSignal): Promise<T> {
  return send<T>(buildUrl(path), {
    method: 'POST',
    headers: { Accept: 'application/json', 'X-Requested-With': 'XMLHttpRequest' },
    body: formData,
    signal,
  })
}
