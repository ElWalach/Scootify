import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, renderHook, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import type { ReactNode } from 'react'
import { describe, expect, it } from 'vitest'
import { loggedInAs, userFixture } from '../test/fixtures/auth'
import { server } from '../test/server'
import { meKey, useLogin, useLogout, useMe } from './auth'

function setup() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
  )
  return { queryClient, wrapper }
}

describe('auth hooks', () => {
  it('useMe resolves 401 to null', async () => {
    const { wrapper } = setup()
    const { result } = renderHook(() => useMe(), { wrapper })
    await waitFor(() => expect(result.current.isSuccess).toBe(true))
    expect(result.current.data).toBeNull()
  })

  it('useMe returns the user', async () => {
    server.use(...loggedInAs('klient'))
    const { wrapper } = setup()
    const { result } = renderHook(() => useMe(), { wrapper })
    await waitFor(() => expect(result.current.data).toEqual(userFixture('klient')))
  })

  it('useLogin seeds the me cache', async () => {
    server.use(http.post('/api/auth/login', () => HttpResponse.json(userFixture('klient'))))
    const { wrapper, queryClient } = setup()
    const { result } = renderHook(() => useLogin(), { wrapper })
    await act(() => result.current.mutateAsync({ login: 'a', haslo: 'b', zapamietaj: false }))
    expect(queryClient.getQueryData(meKey)).toEqual(userFixture('klient'))
  })

  it('useLogout clears me and drops other cached data', async () => {
    server.use(...loggedInAs('klient'))
    const { wrapper, queryClient } = setup()
    queryClient.setQueryData(meKey, userFixture('klient'))
    queryClient.setQueryData(['rides'], [1, 2, 3])
    const { result } = renderHook(() => useLogout(), { wrapper })
    await act(() => result.current.mutateAsync())
    expect(queryClient.getQueryData(meKey)).toBeNull()
    expect(queryClient.getQueryData(['rides'])).toBeUndefined()
  })
})
