import { http, HttpResponse } from 'msw'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { server } from '../test/server'
import { ApiError, apiFetch, apiUpload, apiUrl, resolveApiUrl } from './client'
import type { Page } from './types'

describe('apiUrl', () => {
  afterEach(() => vi.unstubAllEnvs())

  it('is /api under the dev base path', () => {
    expect(apiUrl('/me')).toBe('/api/me')
    expect(apiUrl('admin/rentals.csv')).toBe('/api/admin/rentals.csv')
  })

  it('is prefixed with the app base path when served from the WAR (BASE_URL)', () => {
    vi.stubEnv('BASE_URL', '/scootify/')
    expect(apiUrl('/me')).toBe('/scootify/api/me')
    expect(apiUrl('/uploads/a.jpg')).toBe('/scootify/api/uploads/a.jpg')
  })
})

describe('resolveApiUrl', () => {
  afterEach(() => vi.unstubAllEnvs())

  it('keeps null and non-API URLs unchanged', () => {
    expect(resolveApiUrl(null)).toBeNull()
    expect(resolveApiUrl('https://tile.openstreetmap.org/1/2/3.png')).toBe(
      'https://tile.openstreetmap.org/1/2/3.png',
    )
    expect(resolveApiUrl('/mapa')).toBe('/mapa')
  })

  it('re-bases backend /api URLs under the dev base path (BASE_URL "/")', () => {
    expect(resolveApiUrl('/api/uploads/a1b2c3d4.jpg')).toBe('/api/uploads/a1b2c3d4.jpg')
  })

  it('re-bases backend /api URLs under the WAR base path (BASE_URL "/scootify/")', () => {
    vi.stubEnv('BASE_URL', '/scootify/')
    expect(resolveApiUrl('/api/uploads/a1b2c3d4.jpg')).toBe('/scootify/api/uploads/a1b2c3d4.jpg')
    expect(resolveApiUrl('https://example.com/api/x')).toBe('https://example.com/api/x')
  })
})

describe('apiFetch', () => {
  it('prefixes /api, serialises the query and omits CSRF headers on GET', async () => {
    let seen: Request | undefined
    server.use(
      http.get('/api/scooters', ({ request }) => {
        seen = request
        return HttpResponse.json({ elementy: [{ id: 1 }], strona: 2, liczba: 5, razem: 6 })
      }),
    )

    const page = await apiFetch<Page<{ id: number }>>('/scooters', {
      query: { strona: 2, liczba: 5, strefa: undefined, status: null, wolne: true },
    })

    expect(page.elementy).toEqual([{ id: 1 }])
    const url = new URL(seen!.url)
    expect(url.search).toBe('?strona=2&liczba=5&wolne=true')
    expect(seen!.headers.get('x-requested-with')).toBeNull()
  })

  it('always sends the session cookie', async () => {
    server.use(http.get('/api/me', () => HttpResponse.json({})))
    const spy = vi.spyOn(globalThis, 'fetch')
    await apiFetch('/me')
    expect(spy.mock.calls[0][1]).toMatchObject({ credentials: 'include' })
    spy.mockRestore()
  })

  it('sends JSON body, content type and CSRF header on non-GET', async () => {
    let seen: Request | undefined
    let body: unknown
    server.use(
      http.post('/api/auth/login', async ({ request }) => {
        seen = request
        body = await request.json()
        return HttpResponse.json({ login: 'ala' }, { status: 201 })
      }),
    )

    const res = await apiFetch<{ login: string }>('/auth/login', {
      method: 'POST',
      body: { login: 'ala', haslo: 'x' },
    })

    expect(res).toEqual({ login: 'ala' })
    expect(body).toEqual({ login: 'ala', haslo: 'x' })
    expect(seen!.headers.get('content-type')).toBe('application/json')
    expect(seen!.headers.get('x-requested-with')).toBe('XMLHttpRequest')
  })

  it('returns undefined for 204', async () => {
    server.use(http.delete('/api/reports/1', () => new HttpResponse(null, { status: 204 })))
    await expect(apiFetch('/reports/1', { method: 'DELETE' })).resolves.toBeUndefined()
  })

  it('parses the error envelope into ApiError', async () => {
    server.use(
      http.post('/api/auth/register', () =>
        HttpResponse.json(
          {
            blad: { kod: 'WALIDACJA', komunikat: 'Błędne dane.', pola: { email: 'Niepoprawny.' } },
          },
          { status: 400 },
        ),
      ),
    )

    const error = await apiFetch('/auth/register', { method: 'POST', body: {} }).catch((e) => e)

    expect(error).toBeInstanceOf(ApiError)
    expect(error).toMatchObject({
      status: 400,
      kod: 'WALIDACJA',
      komunikat: 'Błędne dane.',
      pola: { email: 'Niepoprawny.' },
      message: 'Błędne dane.',
    })
  })

  it('defaults pola to an empty object when the envelope omits it', async () => {
    server.use(
      http.get('/api/me', () =>
        HttpResponse.json(
          { blad: { kod: 'NIEZALOGOWANY', komunikat: 'Zaloguj się.' } },
          { status: 401 },
        ),
      ),
    )
    await expect(apiFetch('/me')).rejects.toMatchObject({ status: 401, pola: {} })
  })

  it('falls back to a generic error when the body is not the envelope', async () => {
    server.use(
      http.get('/api/boom', () => new HttpResponse('<html>Bad gateway</html>', { status: 502 })),
    )
    await expect(apiFetch('/boom')).rejects.toMatchObject({
      status: 502,
      kod: 'BLAD_SERWERA',
      komunikat: 'Coś poszło nie tak. Spróbuj ponownie.',
    })
  })

  it('maps network failures to ApiError with status 0', async () => {
    server.use(http.get('/api/down', () => HttpResponse.error()))
    await expect(apiFetch('/down')).rejects.toMatchObject({ status: 0, kod: 'SIEC' })
  })
})

describe('apiUpload', () => {
  it('posts multipart with the CSRF header and without a JSON content type', async () => {
    // Spy on fetch: jsdom's FormData/File cannot be round-tripped through undici + MSW faithfully.
    const spy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValue(HttpResponse.json({ id: 7 }) as unknown as Response)
    const form = new FormData()
    const file = new File(['x'], 'a.png', { type: 'image/png' })
    form.append('zdjecie', file)

    await expect(apiUpload('/reports/7/photo', form)).resolves.toEqual({ id: 7 })

    const [url, init] = spy.mock.calls[0]
    expect(url).toBe('/api/reports/7/photo')
    expect(init).toMatchObject({ method: 'POST', credentials: 'include', body: form })
    const headers = init!.headers as Record<string, string>
    expect(headers['X-Requested-With']).toBe('XMLHttpRequest')
    expect(Object.keys(headers).map((h) => h.toLowerCase())).not.toContain('content-type')
    expect(form.get('zdjecie')).toBe(file)
    spy.mockRestore()
  })

  it('parses the error envelope and maps network failures', async () => {
    server.use(
      http.post('/api/reports/1/photo', () =>
        HttpResponse.json(
          { blad: { kod: 'WALIDACJA', komunikat: 'Plik jest za duży.', pola: { zdjecie: 'x' } } },
          { status: 400 },
        ),
      ),
      http.post('/api/down', () => HttpResponse.error()),
    )
    await expect(apiUpload('/reports/1/photo', new FormData())).rejects.toMatchObject({
      status: 400,
      komunikat: 'Plik jest za duży.',
      pola: { zdjecie: 'x' },
    })
    await expect(apiUpload('/down', new FormData())).rejects.toMatchObject({ kod: 'SIEC' })
  })
})
