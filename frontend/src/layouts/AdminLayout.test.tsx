import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { describe, expect, it, vi } from 'vitest'
import { loggedInAs, userFixture } from '../test/fixtures/auth'
import { renderWithProviders } from '../test/render'
import { server } from '../test/server'
import { AdminLayout } from './AdminLayout'

const renderAdmin = () => renderWithProviders(<AdminLayout />, { route: '/admin' })

describe('AdminLayout – account card', () => {
  it('shows a skeleton while the session loads, then the real name and role', async () => {
    server.use(...loggedInAs(userFixture('administrator', { imieNazwisko: 'Anna Nowak' })))
    renderAdmin()

    expect(screen.getByText('Ładowanie danych konta…')).toBeInTheDocument()
    const card = await screen.findByRole('button', { expanded: false, name: /Anna Nowak/ })
    expect(within(card).getByText('Administrator')).toBeInTheDocument()
    expect(within(card).getByText('AN')).toBeInTheDocument()
    expect(screen.queryByText('Ładowanie danych konta…')).toBeNull()
    expect(screen.queryByText('Panel zarządzania')).toBeNull()
  })

  it('falls back to the login when the name is missing', async () => {
    server.use(...loggedInAs(userFixture('administrator', { imieNazwisko: null })))
    renderAdmin()

    expect(await screen.findByText('administrator@scootify.pl')).toBeInTheDocument()
  })

  it('opens a menu with Ustawienia and Wyloguj się, closes on Escape and returns focus', async () => {
    const user = userEvent.setup()
    server.use(...loggedInAs('administrator'))
    renderAdmin()

    const trigger = await screen.findByRole('button', { name: /Anna Admin/ })
    expect(trigger).toHaveAttribute('aria-expanded', 'false')
    await user.click(trigger)

    expect(trigger).toHaveAttribute('aria-expanded', 'true')
    const menu = screen.getByRole('group', { name: 'Menu konta' })
    expect(within(menu).getByRole('link', { name: 'Ustawienia' })).toHaveAttribute(
      'href',
      '/admin/ustawienia',
    )
    expect(within(menu).getByRole('button', { name: 'Wyloguj się' })).toBeInTheDocument()

    await user.keyboard('{Escape}')
    expect(trigger).toHaveAttribute('aria-expanded', 'false')
    expect(screen.queryByRole('group', { name: 'Menu konta' })).toBeNull()
    expect(trigger).toHaveFocus()
  })

  it('closes the menu on a click outside it', async () => {
    const user = userEvent.setup()
    server.use(...loggedInAs('administrator'))
    renderAdmin()

    const trigger = await screen.findByRole('button', { name: /Anna Admin/ })
    await user.click(trigger)
    expect(screen.getByRole('button', { name: 'Wyloguj się' })).toBeInTheDocument()

    await user.click(document.body)
    expect(screen.queryByRole('button', { name: 'Wyloguj się' })).toBeNull()
  })

  it('logs out: calls the logout endpoint and navigates to /', async () => {
    const user = userEvent.setup()
    const logoutCalls = vi.fn()
    server.use(
      ...loggedInAs('administrator'),
      http.post('/api/auth/logout', () => {
        logoutCalls()
        return new HttpResponse(null, { status: 204 })
      }),
    )
    const { router } = renderAdmin()

    await user.click(await screen.findByRole('button', { name: /Anna Admin/ }))
    await user.click(screen.getByRole('button', { name: 'Wyloguj się' }))

    await waitFor(() => expect(logoutCalls).toHaveBeenCalledTimes(1))
    expect(router.state.location.pathname).toBe('/')
  })
})
