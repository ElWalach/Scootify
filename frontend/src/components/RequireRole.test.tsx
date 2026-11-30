import { screen } from '@testing-library/react'
import { http } from 'msw'
import { describe, expect, it, vi } from 'vitest'
import { apiError, loggedInAs } from '../test/fixtures/auth'
import { renderApp } from '../test/render'
import { server } from '../test/server'

vi.mock('react-leaflet', () => import('../test/mockReactLeaflet'))

describe('RequireRole', () => {
  it('shows a spinner while me is loading', () => {
    renderApp('/app')
    expect(screen.getByRole('status')).toHaveTextContent('Ładowanie…')
  })

  it('sends anonymous visitors to the login page with ?next=', async () => {
    const { router } = renderApp('/app/portfel?tab=1')
    expect(await screen.findByRole('heading', { level: 1, name: 'Witaj ponownie' })).toBeVisible()
    expect(router.state.location.pathname).toBe('/logowanie')
    expect(router.state.location.search).toBe('?next=%2Fapp%2Fportfel%3Ftab%3D1')
  })

  it.each([
    ['klient', '/admin/flota', '/app'],
    ['klient', '/serwis', '/app'],
    ['serwisant', '/app', '/serwis'],
    ['serwisant', '/admin', '/serwis'],
    ['administrator', '/app', '/admin'],
  ] as const)('redirects %s from %s to %s', async (rola, from, home) => {
    server.use(...loggedInAs(rola))
    const { router } = renderApp(from)
    await screen.findByRole('heading', { level: 1 })
    expect(router.state.location.pathname).toBe(home)
  })

  it.each([
    ['klient', '/app/portfel'],
    ['serwisant', '/serwis/zadania'],
    ['administrator', '/admin/flota'],
    ['administrator', '/serwis/zadania'],
  ] as const)('lets %s open %s', async (rola, path) => {
    server.use(...loggedInAs(rola))
    const { router } = renderApp(path)
    await screen.findByRole('heading', { level: 1 })
    expect(router.state.location.pathname).toBe(path)
  })

  it('shows an error state (not the login page) when the session check fails', async () => {
    server.use(
      http.get('/api/auth/me', () =>
        apiError(403, 'BRAK_UPRAWNIEN', 'Twoje konto jest zablokowane. Skontaktuj się z nami.'),
      ),
    )
    renderApp('/app')
    expect(await screen.findByRole('alert')).toHaveTextContent('Twoje konto jest zablokowane.')
  })
})
