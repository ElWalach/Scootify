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

function buildUrl(path: string, query?: ApiFetchOptions['query']): string {
  const params = new URLSearchParams()
  for (const [key, value] of Object.entries(query ?? {})) {
    if (value !== undefined && value !== null) params.set(key, String(value))
  }
  const qs = params.toString()
  return `/api${path.startsWith('/') ? path : `/${path}`}${qs ? `?${qs}` : ''}`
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

/** Typed `fetch` wrapper for `/api/*`: session cookie, CSRF header, JSON body, `ApiError` on failure. */
export async function apiFetch<T>(path: string, options: ApiFetchOptions = {}): Promise<T> {
  const { method = 'GET', body, query, signal } = options
  const headers: Record<string, string> = { Accept: 'application/json' }
  if (method !== 'GET') {
    headers['X-Requested-With'] = 'XMLHttpRequest'
    headers['Content-Type'] = 'application/json'
  }

  let res: Response
  try {
    res = await fetch(buildUrl(path, query), {
      method,
      headers,
      credentials: 'include',
      body: body === undefined ? undefined : JSON.stringify(body),
      signal,
    })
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
