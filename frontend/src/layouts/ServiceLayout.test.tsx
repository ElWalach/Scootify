import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { describe, expect, it, vi } from 'vitest'
import { loggedInAs } from '../test/fixtures/auth'
import { renderWithProviders } from '../test/render'
import { server } from '../test/server'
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
