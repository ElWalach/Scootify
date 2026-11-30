import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { accountHandlers } from '../../test/fixtures/account'
import { loggedInAs } from '../../test/fixtures/auth'
import { catalogHandlers } from '../../test/fixtures/catalog'
import { activeRide, rideFixture } from '../../test/fixtures/rides'
import { endOk, pauseConflict, pauseOk, rideSummaryFixture } from '../../test/fixtures/rideFlow'
import { renderApp } from '../../test/render'
import { server } from '../../test/server'

vi.mock('react-leaflet', () => import('../../test/mockReactLeaflet'))

const renderRide = (route = '/app/przejazd') => {
  server.use(...loggedInAs('klient'), ...catalogHandlers, ...accountHandlers)
  return renderApp(route)
}

describe('ActiveRidePage', () => {
  it('shows an empty state when there is no running ride', async () => {
    renderRide()
    expect(
      await screen.findByRole('heading', { name: 'Nie masz aktywnego przejazdu' }),
    ).toBeVisible()
    expect(screen.getByRole('link', { name: 'Znajdź hulajnogę' })).toHaveAttribute('href', '/app')
  })

  it('shows the timer, cost, distance and battery of the running ride', async () => {
    server.use(...activeRide(rideFixture()))
    renderRide()

    // czasSek 125 at the last answer; a few seconds may have passed since then.
    expect(await screen.findByText(/^02:0[5-7]$/)).toBeInTheDocument()
    expect(screen.getByText(/^3,58\szł$/)).toBeInTheDocument()
    expect(screen.getByText(/^0,5\skm$/)).toBeInTheDocument()
    expect(screen.getByText('82%')).toBeInTheDocument()
    expect(screen.getByText('Przejazd w toku')).toBeInTheDocument()
  })

  it('shows the warning and the report link with the scooter id', async () => {
    server.use(...activeRide(rideFixture()))
    renderRide()

    expect(
      await screen.findByText('Zakończ przejazd w strefie parkowania, aby uniknąć opłaty 20 zł.'),
    ).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Problem z pojazdem? Zgłoś usterkę' })).toHaveAttribute(
      'href',
      '/app/zglos-usterke?hulajnoga=1',
    )
  })

  it('pauses and resumes the ride', async () => {
    server.use(...activeRide(rideFixture()), pauseOk())
    renderRide()

    await userEvent.click(await screen.findByRole('button', { name: 'Pauza' }))

    expect(await screen.findByText('Przejazd wstrzymany')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Wznów' })).toBeInTheDocument()
  })

  it('refreshes and explains a conflict on pause', async () => {
    server.use(...activeRide(rideFixture()), pauseConflict())
    renderRide()

    await userEvent.click(await screen.findByRole('button', { name: 'Pauza' }))

    expect(
      await screen.findByText(
        'Przejazd jest już zakończony albo zmienił stan. Odświeżyliśmy dane.',
      ),
    ).toBeInTheDocument()
  })

  it('confirms the end of the ride and opens the summary with the penalty', async () => {
    server.use(...activeRide(rideFixture()), endOk(rideSummaryFixture()))
    const { router } = renderRide()

    await userEvent.click(await screen.findByRole('button', { name: 'Zakończ przejazd' }))
    const dialog = await screen.findByRole('dialog', { name: 'Zakończyć przejazd?' })
    await userEvent.click(within(dialog).getByRole('button', { name: 'Zakończ przejazd' }))

    await waitFor(() => expect(router.state.location.pathname).toBe('/app/przejazd/7/podsumowanie'))
    expect(
      await screen.findByRole('heading', { level: 1, name: 'Podsumowanie przejazdu' }),
    ).toBeVisible()
    expect(screen.getByText(/^27,00\szł$/, { selector: 'dd' })).toBeInTheDocument()
    expect(screen.getByText('Opłata poza strefą parkowania')).toBeInTheDocument()
    expect(screen.getByText(/^20,00\szł$/, { selector: 'dd' })).toBeInTheDocument()
    expect(screen.getByText(/^21,20\szł$/)).toBeInTheDocument()
  })

  it('closes the confirmation without ending the ride', async () => {
    const endCalls = vi.fn()
    server.use(...activeRide(rideFixture()), endOk(rideSummaryFixture(), endCalls))
    const { router } = renderRide()

    await userEvent.click(await screen.findByRole('button', { name: 'Zakończ przejazd' }))
    const dialog = await screen.findByRole('dialog', { name: 'Zakończyć przejazd?' })
    await userEvent.click(within(dialog).getByRole('button', { name: 'Anuluj' }))

    expect(router.state.location.pathname).toBe('/app/przejazd')
    expect(endCalls).not.toHaveBeenCalled()
  })
})
