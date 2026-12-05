import { screen } from '@testing-library/react'
import { beforeEach, describe, expect, it } from 'vitest'
import { accountHandlers } from '../../test/fixtures/account'
import { loggedInAs } from '../../test/fixtures/auth'
import { catalogHandlers } from '../../test/fixtures/catalog'
import { reportHandlers } from '../../test/fixtures/reports'
import { rideHistoryHandlers } from '../../test/fixtures/rideHistory'
import { expectNoAxeViolations } from '../../test/a11y'
import { mockViewport } from '../../test/matchMedia'
import { renderApp } from '../../test/render'
import { server } from '../../test/server'

/**
 * Every client page whose layout changed for tablets and desktops (issue #123). Each runs at a phone width (the
 * unchanged baseline) and at a desktop width; the page must be accessible in both.
 */
const PAGES = [
  '/app/przejazd',
  '/app/przejazdy',
  '/app/portfel',
  '/app/profil',
  '/app/zgloszenia',
  '/app/zglos-usterke',
  '/app/odblokuj',
]

beforeEach(() => {
  server.use(
    ...loggedInAs('klient'),
    ...accountHandlers,
    ...catalogHandlers,
    ...rideHistoryHandlers,
    ...reportHandlers,
  )
})

describe('client pages across breakpoints', () => {
  it.each([390, 1440])(
    'renders each changed page accessibly at %ipx',
    async (width) => {
      for (const route of PAGES) {
        mockViewport(width)
        const { unmount } = renderApp(route)
        expect(
          await screen.findByRole('heading', { level: 1 }, { timeout: 5000 }),
        ).toBeInTheDocument()
        await expectNoAxeViolations()
        unmount()
      }
    },
    60_000,
  )
})
