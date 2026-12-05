import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { catalogHandlers } from '../../test/fixtures/catalog'
import { loggedInAs } from '../../test/fixtures/auth'
import { accountHandlers } from '../../test/fixtures/account'
import { activeRide, rideFixture } from '../../test/fixtures/rides'
import { scooterSearchHandler } from '../../test/fixtures/rideFlow'
import { renderApp } from '../../test/render'
import { server } from '../../test/server'
import { expectNoAxeViolations } from '../../test/a11y'

vi.mock('react-leaflet', () => import('../../test/mockReactLeaflet'))

// Defaults first in one call: within a call the first handler wins, and the search must beat the catalog's
// GET /api/scooters. Tests add their own overrides afterwards, which take priority.
beforeEach(() => {
  server.use(...loggedInAs('klient'), scooterSearchHandler, ...catalogHandlers, ...accountHandlers)
})

const renderUnlockByCode = () => renderApp('/app/odblokuj')

describe('UnlockByCodePage', () => {
  it('finds the scooter by its code (case-insensitive) and opens the unlock screen', async () => {
    const { router } = renderUnlockByCode()
    await screen.findByLabelText('Kod hulajnogi')

    await userEvent.type(screen.getByLabelText('Kod hulajnogi'), 'sc-0427')
    await userEvent.click(screen.getByRole('button', { name: 'Dalej' }))

    await waitFor(() => expect(router.state.location.pathname).toBe('/app/odblokuj/1'))

    await expectNoAxeViolations()
  })

  it('shows an inline error for an unknown code and stays on the page', async () => {
    const { router } = renderUnlockByCode()
    await screen.findByLabelText('Kod hulajnogi')

    await userEvent.type(screen.getByLabelText('Kod hulajnogi'), 'SC-9999')
    await userEvent.click(screen.getByRole('button', { name: 'Dalej' }))

    expect(
      await screen.findByText('Nie znaleziono hulajnogi o tym kodzie. Sprawdź kod na kierownicy.'),
    ).toBeInTheDocument()
    expect(screen.getByLabelText('Kod hulajnogi')).toHaveAttribute('aria-invalid', 'true')
    expect(router.state.location.pathname).toBe('/app/odblokuj')
  })

  it('does not search for an empty code', async () => {
    renderUnlockByCode()
    await screen.findByLabelText('Kod hulajnogi')

    await userEvent.click(screen.getByRole('button', { name: 'Dalej' }))

    expect(await screen.findByText('Podaj kod hulajnogi.')).toBeInTheDocument()
  })

  it('sends a user with an active ride to the ride screen', async () => {
    server.use(...activeRide(rideFixture()))
    const { router } = renderUnlockByCode()

    await waitFor(() => expect(router.state.location.pathname).toBe('/app/przejazd'))
    expect(await screen.findByRole('heading', { level: 1, name: 'Aktywny przejazd' })).toBeVisible()
  })
})
