import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { expectNoAxeViolations } from '../test/a11y'
import { loggedInAs } from '../test/fixtures/auth'
import { serviceTaskHandlers } from '../test/fixtures/service/tasks'
import { renderApp, renderWithProviders } from '../test/render'
import { server } from '../test/server'
import { stubViewport } from '../test/viewport'
import { ServiceLayout } from './ServiceLayout'

const renderService = () => renderWithProviders(<ServiceLayout />, { route: '/serwis' })

describe('ServiceLayout – account menu', () => {
  it('shows the serwisant avatar once the session is loaded', async () => {
    server.use(...loggedInAs('serwisant'))
    renderService()

    expect(
      await screen.findByRole('button', { name: 'Menu konta: Adam Serwis' }),
    ).toHaveTextContent('AS')
  })

  it('opens a menu with the name, role and logout (no settings link for serwisant)', async () => {
    const user = userEvent.setup()
    server.use(...loggedInAs('serwisant'))
    renderService()

    const trigger = await screen.findByRole('button', { name: 'Menu konta: Adam Serwis' })
    await user.click(trigger)

    expect(trigger).toHaveAttribute('aria-expanded', 'true')
    expect(screen.getByText('Serwisant')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Wyloguj się' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Ustawienia' })).toBeNull()

    await user.keyboard('{Escape}')
    expect(screen.queryByRole('button', { name: 'Wyloguj się' })).toBeNull()
    expect(trigger).toHaveFocus()
  })

  it('logs out: calls the logout endpoint and navigates to /', async () => {
    const user = userEvent.setup()
    const logoutCalls = vi.fn()
    server.use(
      ...loggedInAs('serwisant'),
      http.post('/api/auth/logout', () => {
        logoutCalls()
        return new HttpResponse(null, { status: 204 })
      }),
    )
    const { router } = renderService()

    await user.click(await screen.findByRole('button', { name: 'Menu konta: Adam Serwis' }))
    await user.click(screen.getByRole('button', { name: 'Wyloguj się' }))

    await waitFor(() => expect(logoutCalls).toHaveBeenCalledTimes(1))
    expect(router.state.location.pathname).toBe('/')
  })
})

describe('ServiceLayout – desktop shell (lg)', () => {
  beforeEach(() => {
    server.use(...serviceTaskHandlers)
    stubViewport(true)
  })
  afterEach(() => vi.unstubAllGlobals())

  it('shows the dark sidebar with the shift and the navigation, and no phone account row', async () => {
    server.use(...loggedInAs('serwisant'))
    renderWithProviders(<ServiceLayout />, { route: '/serwis' })

    const nav = await screen.findByRole('navigation', { name: 'Nawigacja serwisanta' })
    expect(
      within(nav)
        .getAllByRole('link')
        .map((link) => link.textContent),
    ).toEqual(['Mapa', 'Zadania', 'Skanuj', 'Naprawy'])
    expect(await screen.findByText('Zmiana 14:00–22:00')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Adam Serwis/ })).toBeInTheDocument()
  })

  it('marks the active link with aria-current and keeps the others plain', async () => {
    server.use(...loggedInAs('serwisant'))
    renderWithProviders(<ServiceLayout />, { route: '/serwis/zadania' })

    const nav = await screen.findByRole('navigation', { name: 'Nawigacja serwisanta' })
    expect(within(nav).getByRole('link', { name: 'Zadania' })).toHaveAttribute(
      'aria-current',
      'page',
    )
    expect(within(nav).getByRole('link', { name: 'Mapa' })).not.toHaveAttribute('aria-current')
  })

  it('has one account menu that opens and logs out', async () => {
    const user = userEvent.setup()
    const logoutCalls = vi.fn()
    server.use(
      ...loggedInAs('serwisant'),
      http.post('/api/auth/logout', () => {
        logoutCalls()
        return new HttpResponse(null, { status: 204 })
      }),
    )
    const { router } = renderWithProviders(<ServiceLayout />, { route: '/serwis' })

    await user.click(await screen.findByRole('button', { name: /Adam Serwis/ }))
    await user.click(screen.getByRole('button', { name: 'Wyloguj się' }))

    await waitFor(() => expect(logoutCalls).toHaveBeenCalledTimes(1))
    expect(router.state.location.pathname).toBe('/')
  })

  it('lets an administrator into the service area and opens their account menu there', async () => {
    const user = userEvent.setup()
    server.use(...loggedInAs('administrator'))
    const { router } = renderApp('/serwis/zadania')

    expect(await screen.findByRole('navigation', { name: 'Nawigacja serwisanta' })).toBeVisible()
    expect(router.state.location.pathname).toBe('/serwis/zadania')

    const trigger = await screen.findByRole('button', { name: /Anna Admin/ })
    await user.click(trigger)
    expect(trigger).toHaveAttribute('aria-expanded', 'true')
    expect(screen.getByRole('button', { name: 'Wyloguj się' })).toBeInTheDocument()
    // The admin's own settings are not part of the service menu.
    expect(screen.queryByRole('link', { name: 'Ustawienia' })).toBeNull()
  })

  it('sends a client who opens the service area back to the client home', async () => {
    server.use(...loggedInAs('klient'))
    const { router } = renderApp('/serwis')

    await waitFor(() => expect(router.state.location.pathname).toBe('/app'))
  })

  it('has no axe violations', async () => {
    server.use(...loggedInAs('serwisant'))
    renderWithProviders(<ServiceLayout />, { route: '/serwis' })

    await screen.findByRole('button', { name: /Adam Serwis/ })
    await screen.findByText('Zmiana 14:00–22:00')

    await expectNoAxeViolations()
  })
})
