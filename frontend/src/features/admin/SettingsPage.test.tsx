import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { describe, expect, it, vi } from 'vitest'
import { loggedInAs, apiError, userFixture } from '../../test/fixtures/auth'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import SettingsPage from './SettingsPage'
import { expectNoAxeViolations } from '../../test/a11y'

describe('SettingsPage', () => {
  it('shows the administrator account details', async () => {
    server.use(
      ...loggedInAs(
        userFixture('administrator', {
          imieNazwisko: 'Anna Nowak',
          email: 'anna@scootify.pl',
          telefon: '+48 500 100 200',
        }),
      ),
    )
    renderWithProviders(<SettingsPage />, { route: '/admin/ustawienia' })

    expect(await screen.findByRole('heading', { level: 1, name: 'Ustawienia' })).toBeInTheDocument()
    expect(screen.getByText('Anna Nowak')).toBeInTheDocument()
    expect(screen.getByText('anna@scootify.pl')).toBeInTheDocument()
    expect(screen.getByText('+48 500 100 200')).toBeInTheDocument()
    expect(screen.getByText('administrator@scootify.pl')).toBeInTheDocument()
    expect(screen.getByText('Administrator')).toBeInTheDocument()

    await expectNoAxeViolations()
  })

  it('shows a dash for profile fields the account does not have', async () => {
    server.use(...loggedInAs(userFixture('administrator', { imieNazwisko: null, telefon: null })))
    renderWithProviders(<SettingsPage />, { route: '/admin/ustawienia' })

    await screen.findByRole('heading', { level: 1, name: 'Ustawienia' })
    expect(screen.getAllByText('—')).toHaveLength(2)
  })

  it('logs out: calls the logout endpoint and leaves the admin area', async () => {
    const user = userEvent.setup()
    const logoutCalls = vi.fn()
    server.use(
      ...loggedInAs('administrator'),
      http.post('/api/auth/logout', () => {
        logoutCalls()
        return new HttpResponse(null, { status: 204 })
      }),
    )
    const { router } = renderWithProviders(<SettingsPage />, { route: '/admin/ustawienia' })

    await user.click(await screen.findByRole('button', { name: 'Wyloguj się' }))

    await waitFor(() => expect(logoutCalls).toHaveBeenCalledTimes(1))
    expect(router.state.location.pathname).toBe('/logowanie')
  })

  it('shows an error state with a retry when the account cannot be loaded', async () => {
    const user = userEvent.setup()
    server.use(
      http.get('/api/auth/me', () =>
        apiError(500, 'BLAD_SERWERA', 'Coś poszło nie tak. Spróbuj ponownie.'),
      ),
    )
    renderWithProviders(<SettingsPage />, { route: '/admin/ustawienia' })

    expect(await screen.findByRole('alert')).toHaveTextContent('Nie udało się pobrać danych konta.')

    server.resetHandlers()
    server.use(...loggedInAs('administrator'))
    await user.click(screen.getByRole('button', { name: 'Spróbuj ponownie' }))
    expect(await screen.findByRole('heading', { level: 1, name: 'Ustawienia' })).toBeInTheDocument()
  })
})
