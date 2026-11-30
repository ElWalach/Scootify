import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { renderHook, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import type { ReactNode } from 'react'
import { describe, expect, it } from 'vitest'
import { catalogHandlers, pricingFixture, scootersFixture } from '../test/fixtures/catalog'
import { server } from '../test/server'
import { ApiError } from './client'
import { scooterQueryParams, usePricing, useScooters, useSendContact } from './catalog'

function wrapper({ children }: { children: ReactNode }) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>
}

describe('scooterQueryParams', () => {
  it('joins statuses into a comma list and keeps other params', () => {
    expect(scooterQueryParams({ status: ['dostepna', 'do_naladowania'], bateriaOd: 50 })).toEqual({
      status: 'dostepna,do_naladowania',
      bateriaOd: 50,
    })
  })

  it('omits an empty status list', () => {
    expect(scooterQueryParams({ status: [] }).status).toBeUndefined()
  })
})

describe('catalog hooks', () => {
  it('useScooters sends filters as query params and returns the page', async () => {
    let url: URL | undefined
    server.use(
      http.get('/api/scooters', ({ request }) => {
        url = new URL(request.url)
        return HttpResponse.json({ elementy: scootersFixture, strona: 1, liczba: 20, razem: 4 })
      }),
    )
    const { result } = renderHook(
      () => useScooters({ status: ['dostepna'], bateriaOd: 50, liczba: 100 }),
      { wrapper },
    )
    await waitFor(() => expect(result.current.isSuccess).toBe(true))
    expect(result.current.data?.razem).toBe(4)
    expect(url?.searchParams.get('status')).toBe('dostepna')
    expect(url?.searchParams.get('bateriaOd')).toBe('50')
    expect(url?.searchParams.get('liczba')).toBe('100')
  })

  it('usePricing returns tariffs from the API', async () => {
    server.use(...catalogHandlers)
    const { result } = renderHook(() => usePricing(), { wrapper })
    await waitFor(() => expect(result.current.isSuccess).toBe(true))
    expect(result.current.data).toEqual(pricingFixture)
  })

  it('useSendContact surfaces field errors as ApiError', async () => {
    server.use(
      http.post('/api/contact', () =>
        HttpResponse.json(
          {
            blad: {
              kod: 'WALIDACJA',
              komunikat: 'Popraw dane.',
              pola: { email: 'Nieprawidłowy e-mail.' },
            },
          },
          { status: 400 },
        ),
      ),
    )
    const { result } = renderHook(() => useSendContact(), { wrapper })
    result.current.mutate({ imie: 'Jan', email: 'x', wiadomosc: 'Dzień dobry, pytanie…' })
    await waitFor(() => expect(result.current.isError).toBe(true))
    const err = result.current.error as ApiError
    expect(err.status).toBe(400)
    expect(err.pola.email).toBe('Nieprawidłowy e-mail.')
  })
})
