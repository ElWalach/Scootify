import { screen, within } from '@testing-library/react'
import { beforeEach, describe, expect, it } from 'vitest'
import { accountHandlers } from '../test/fixtures/account'
import { loggedInAs } from '../test/fixtures/auth'
import { catalogHandlers } from '../test/fixtures/catalog'
import { expectNoAxeViolations } from '../test/a11y'
import { renderApp } from '../test/render'
import { server } from '../test/server'
import { mockViewport } from '../test/matchMedia'

beforeEach(() => {
  server.use(...loggedInAs('klient'), ...accountHandlers, ...catalogHandlers)
})

describe('ClientLayout navigation', () => {
  it('phones keep the bottom tab bar and render no top bar', async () => {
    mockViewport(390)
    renderApp('/app/portfel')

    const nav = await screen.findByRole('navigation', { name: 'Nawigacja klienta' })
    expect(nav).toHaveClass('bottom-0')
    expect(within(nav).getByRole('link', { name: 'Portfel' })).toHaveAttribute(
      'aria-current',
      'page',
    )
    expect(screen.queryByRole('banner')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Menu konta/ })).not.toBeInTheDocument()
  })

  it('desktop shows a top bar with the same links, aria-current on the active one, and no bottom bar', async () => {
    mockViewport(1440)
    renderApp('/app/portfel')

    const nav = await screen.findByRole('navigation', { name: 'Nawigacja klienta' })
    expect(screen.getByRole('banner')).toContainElement(nav)
    expect(nav).not.toHaveClass('bottom-0')
    expect(
      within(nav)
        .getAllByRole('link')
        .map((link) => link.textContent),
    ).toEqual(['Mapa', 'Przejazdy', 'Portfel', 'Profil'])
    expect(within(nav).getByRole('link', { name: 'Portfel' })).toHaveAttribute(
      'aria-current',
      'page',
    )
    expect(within(nav).getByRole('link', { name: 'Mapa' })).not.toHaveAttribute('aria-current')
    expect(await screen.findByRole('button', { name: 'Menu konta: Jan Kowalski' })).toBeVisible()

    await expectNoAxeViolations()
  })
})
