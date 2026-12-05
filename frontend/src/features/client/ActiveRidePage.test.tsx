import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { accountHandlers } from '../../test/fixtures/account'
import { apiError, loggedInAs } from '../../test/fixtures/auth'
import { catalogHandlers } from '../../test/fixtures/catalog'
import { activeRide, rideFixture } from '../../test/fixtures/rides'
import { endOk, pauseConflict, pauseOk, rideSummaryFixture } from '../../test/fixtures/rideFlow'
import { renderApp } from '../../test/render'
import { server } from '../../test/server'
import { expectNoAxeViolations } from '../../test/a11y'
import { mockViewport } from '../../test/matchMedia'

vi.mock('react-leaflet', () => import('../../test/mockReactLeaflet'))

const CONFLICT_MESSAGE = 'Przejazd jest już zakończony albo zmienił stan. Odświeżyliśmy dane.'

// Defaults go in before each test, so the overrides a test adds later take priority over them.
beforeEach(() => {
  server.use(...loggedInAs('klient'), ...catalogHandlers, ...accountHandlers)
})

const renderRide = (route = '/app/przejazd') => renderApp(route)

afterEach(() => {
  vi.restoreAllMocks()
})

describe('ActiveRidePage', () => {
  it('shows an empty state when there is no running ride', async () => {
    renderRide()
    expect(
      await screen.findByRole('heading', { name: 'Nie masz aktywnego przejazdu' }),
    ).toBeVisible()
    expect(screen.getByRole('link', { name: 'Znajdź hulajnogę' })).toHaveAttribute('href', '/app')

    await expectNoAxeViolations()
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

  it('keeps the view and shows a notice when a refresh fails after the ride was loaded', async () => {
    let failing = false
    server.use(
      http.get('/api/rides/active', () =>
        failing ? apiError(500, 'BLAD_SERWERA', 'Błąd serwera.') : HttpResponse.json(rideFixture()),
      ),
      pauseConflict(),
    )
    renderRide()
    await screen.findByText(/^02:0[5-7]$/)

    // A 409 on pause refetches the ride; that refetch fails.
    failing = true
    await userEvent.click(screen.getByRole('button', { name: 'Pauza' }))

    expect(
      await screen.findByText('Nie udało się odświeżyć przejazdu. Dane mogą być nieaktualne.'),
    ).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Pauza' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Zakończ przejazd' })).toBeInTheDocument()
    expect(screen.getByText(/^0[2-3]:\d\d$/)).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Nie masz aktywnego przejazdu' })).toBeNull()
  })

  it('refreshes and explains a conflict on pause', async () => {
    server.use(...activeRide(rideFixture()), pauseConflict())
    renderRide()

    await userEvent.click(await screen.findByRole('button', { name: 'Pauza' }))

    expect(await screen.findByText(CONFLICT_MESSAGE)).toBeInTheDocument()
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

  it('goes to the summary without ever showing the "no ride" state', async () => {
    let ended = false
    server.use(
      http.get('/api/rides/active', () =>
        ended ? new HttpResponse(null, { status: 204 }) : HttpResponse.json(rideFixture()),
      ),
      endOk(rideSummaryFixture(), () => {
        ended = true
      }),
    )
    const { router } = renderRide()
    const flashes = vi.fn()
    const observer = new MutationObserver(() => {
      if (screen.queryByText('Nie masz aktywnego przejazdu')) flashes()
    })
    observer.observe(document.body, { childList: true, subtree: true, characterData: true })

    try {
      await userEvent.click(await screen.findByRole('button', { name: 'Zakończ przejazd' }))
      const dialog = await screen.findByRole('dialog', { name: 'Zakończyć przejazd?' })
      await userEvent.click(within(dialog).getByRole('button', { name: 'Zakończ przejazd' }))
      await waitFor(() =>
        expect(router.state.location.pathname).toBe('/app/przejazd/7/podsumowanie'),
      )
      expect(
        await screen.findByRole('heading', { level: 1, name: 'Podsumowanie przejazdu' }),
      ).toBeVisible()
    } finally {
      observer.disconnect()
    }
    expect(flashes).not.toHaveBeenCalled()
  })

  it('shows a notice and a top-up link when the ride ended unpaid', async () => {
    const base = rideSummaryFixture()
    server.use(
      ...activeRide(rideFixture()),
      endOk({ ...base, przejazd: { ...base.przejazd, status: 'nieoplacony' } }),
    )
    const { router } = renderRide()

    await userEvent.click(await screen.findByRole('button', { name: 'Zakończ przejazd' }))
    const dialog = await screen.findByRole('dialog', { name: 'Zakończyć przejazd?' })
    await userEvent.click(within(dialog).getByRole('button', { name: 'Zakończ przejazd' }))

    await waitFor(() => expect(router.state.location.pathname).toBe('/app/przejazd/7/podsumowanie'))
    expect(await screen.findByText(/Saldo jest za niskie/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Doładuj portfel' })).toHaveAttribute(
      'href',
      '/app/portfel',
    )
  })

  it('shows the conflict message with the empty state when the end conflicts and the ride is gone', async () => {
    let ended = false
    server.use(
      http.get('/api/rides/active', () =>
        ended ? new HttpResponse(null, { status: 204 }) : HttpResponse.json(rideFixture()),
      ),
    )
    const endHandlerSeen = vi.fn()
    server.use(
      http.post('/api/rides/:id/end', () => {
        endHandlerSeen()
        ended = true
        return apiError(409, 'KONFLIKT', 'Przejazd jest już zakończony.')
      }),
    )
    renderRide()

    await userEvent.click(await screen.findByRole('button', { name: 'Zakończ przejazd' }))
    const dialog = await screen.findByRole('dialog', { name: 'Zakończyć przejazd?' })
    await userEvent.click(within(dialog).getByRole('button', { name: 'Zakończ przejazd' }))

    expect(
      await screen.findByRole('heading', { name: 'Nie masz aktywnego przejazdu' }),
    ).toBeVisible()
    expect(screen.getByRole('alert')).toHaveTextContent(CONFLICT_MESSAGE)
    expect(endHandlerSeen).toHaveBeenCalledTimes(1)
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

describe('ActiveRidePage on desktop', () => {
  it('puts the ride stats and the controls in a side panel next to the map', async () => {
    mockViewport(1440)
    server.use(...activeRide())
    renderRide()

    const controls = await screen.findByRole('region', { name: 'Sterowanie przejazdem' })
    expect(within(controls).getByRole('button', { name: 'Zakończ przejazd' })).toBeVisible()
    expect(screen.getByRole('region', { name: 'Stan przejazdu' })).toBeVisible()
    expect(screen.getByText('Przejazd w toku')).toBeVisible()

    await expectNoAxeViolations()
  })
})
