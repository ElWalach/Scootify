import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { accountHandlers } from '../../test/fixtures/account'
import { apiError, loggedInAs } from '../../test/fixtures/auth'
import { catalogHandlers } from '../../test/fixtures/catalog'
import { activeRide, rideFixture } from '../../test/fixtures/rides'
import { rentFails, rentOk } from '../../test/fixtures/rideFlow'
import { renderApp } from '../../test/render'
import { server } from '../../test/server'
import { UNLOCK_STEP_MS } from './ride/utils'
import { expectNoAxeViolations } from '../../test/a11y'

vi.mock('react-leaflet', () => import('../../test/mockReactLeaflet'))

beforeEach(() => {
  // Real time still flows (waitFor and MSW keep working), but the unlock steps are advanced explicitly.
  vi.useFakeTimers({ shouldAdvanceTime: true })
  // Defaults go in first: a test's own server.use() below is added later, so it takes priority over them.
  server.use(...loggedInAs('klient'), ...catalogHandlers, ...accountHandlers)
})

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

const setup = () => userEvent.setup({ advanceTimers: (ms) => vi.advanceTimersByTime(ms) })

/** Reduced motion is requested through matchMedia; jsdom has none by default. */
const stubReducedMotion = (matches: boolean) =>
  vi.stubGlobal('matchMedia', (query: string) => ({
    matches: matches && query === '(prefers-reduced-motion: reduce)',
    media: query,
  }))

const renderUnlock = (route = '/app/odblokuj/1') => renderApp(route)

/** Active ride answers `204` until the rent succeeded, then the ride (stateful like the API). */
const rideAfterRent = (gate?: Promise<void>) => {
  let rented = false
  const ride = rideFixture({ id: 7 })
  const rentCalls: number[] = []
  return {
    ride,
    rentCalls,
    handlers: [
      http.get('/api/rides/active', () =>
        rented ? HttpResponse.json(ride) : new HttpResponse(null, { status: 204 }),
      ),
      http.post('/api/scooters/:id/rent', async () => {
        rentCalls.push(1)
        if (gate) await gate
        rented = true
        return HttpResponse.json(ride, { status: 201 })
      }),
    ],
  }
}

const confirmButton = () => screen.findByRole('button', { name: 'Odblokuj hulajnogę' })

describe('UnlockPage – preview', () => {
  it('shows the unlock fee, the minute rate and the balance before anything is sent', async () => {
    const rentCalls: number[] = []
    server.use(rentOk(rideFixture(), () => rentCalls.push(1)))
    renderUnlock()

    expect(await confirmButton()).toBeEnabled()
    expect(screen.getByText('SC-0427')).toBeInTheDocument()
    expect(screen.getByText(/^2,99\szł$/)).toBeInTheDocument()
    expect(screen.getByText(/^0,59\szł$/)).toBeInTheDocument()
    expect(screen.getByText(/^48,20\szł$/)).toBeInTheDocument()
    expect(rentCalls).toHaveLength(0)

    await expectNoAxeViolations()
  })

  it('waits for the wallet before showing what the user confirms', async () => {
    let walletRequested = false
    let answerWallet!: () => void
    const walletGate = new Promise<void>((resolve) => {
      answerWallet = resolve
    })
    server.use(
      http.get('/api/me/wallet', async () => {
        walletRequested = true
        await walletGate
        return HttpResponse.json({
          saldo: 48.2,
          aktywnyPakiet: null,
          metodaPlatnosci: { typ: 'karta', ostatnie4: '4242' },
        })
      }),
    )
    renderUnlock()

    // The wallet request is in flight and held; the other queries get time to settle.
    await waitFor(() => expect(walletRequested).toBe(true))
    await act(async () => {
      await vi.advanceTimersByTimeAsync(500)
    })
    expect(screen.queryByRole('heading', { name: 'Odblokuj hulajnogę' })).toBeNull()
    expect(screen.queryByRole('button', { name: 'Odblokuj hulajnogę' })).toBeNull()

    answerWallet()
    expect(await confirmButton()).toBeEnabled()
    expect(screen.getByText(/^48,20\szł$/)).toBeInTheDocument()
  })

  it('shows a retry, not dashes, when the wallet cannot be loaded', async () => {
    server.use(http.get('/api/me/wallet', () => apiError(500, 'BLAD_SERWERA', 'Błąd serwera.')))
    renderUnlock()

    expect(
      await screen.findByText('Nie udało się pobrać cennika lub salda portfela.'),
    ).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Spróbuj ponownie' })).toBeInTheDocument()
    expect(screen.queryByText('–')).toBeNull()
  })

  it('shows "not available" and disables the confirm button for a scooter in use', async () => {
    server.use(
      http.get('/api/scooters/:id', () =>
        HttpResponse.json({
          id: 1,
          kodQr: 'SC-0427',
          status: 'w_uzyciu',
          bateria: 82,
          szerokosc: 50.06,
          dlugosc: 19.93,
          zasiegKm: 53.3,
          model: { id: 2, producent: 'Segway', nazwa: 'Ninebot Max G30', maxPredkosc: 25 },
          strefa: { id: 1, nazwa: 'Rynek Główny', typ: 'parkowanie' },
          numerSeryjny: null,
          dataZakupu: null,
          online: true,
        }),
      ),
    )
    renderUnlock()

    expect(await screen.findByText('Ta hulajnoga jest teraz niedostępna.')).toBeInTheDocument()
    expect(await confirmButton()).toBeDisabled()
  })

  it('shows a not-found state for an unknown scooter (404)', async () => {
    renderUnlock('/app/odblokuj/99')
    expect(await screen.findByRole('heading', { name: 'Nie znaleziono hulajnogi' })).toBeVisible()
    expect(screen.getByRole('link', { name: 'Wpisz inny kod' })).toHaveAttribute(
      'href',
      '/app/odblokuj',
    )
  })

  it('offers a retry, not not-found, when the scooter request fails', async () => {
    server.use(http.get('/api/scooters/:id', () => apiError(500, 'BLAD_SERWERA', 'Błąd serwera.')))
    renderUnlock()

    expect(await screen.findByText('Nie udało się pobrać hulajnogi.')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Nie znaleziono hulajnogi' })).toBeNull()
  })

  it('sends a user with a running ride to the ride screen', async () => {
    server.use(...activeRide(rideFixture()))
    const { router } = renderUnlock()
    await waitFor(() => expect(router.state.location.pathname).toBe('/app/przejazd'))
  })
})

describe('UnlockPage – unlock', () => {
  it('rents exactly once on a double click, shows no step before the rent answers, then opens the ride', async () => {
    const user = setup()
    let release!: () => void
    const gate = new Promise<void>((resolve) => {
      release = resolve
    })
    const { handlers, rentCalls } = rideAfterRent(gate)
    server.use(...handlers)
    const { router } = renderUnlock()

    await user.dblClick(await confirmButton())

    expect(await screen.findByRole('heading', { level: 1, name: 'Odblokowywanie…' })).toBeVisible()
    await act(async () => {
      await vi.advanceTimersByTimeAsync(3000)
    })
    expect(rentCalls).toEqual([1])
    expect(screen.queryByText(/^Zrobione:/)).toBeNull()

    await act(async () => {
      release()
    })
    await act(async () => {
      await vi.advanceTimersByTimeAsync(UNLOCK_STEP_MS)
    })
    expect(await screen.findByText('Zrobione: Połączono z pojazdem')).toBeInTheDocument()

    for (let i = 0; i < 4; i++) {
      await act(async () => {
        await vi.advanceTimersByTimeAsync(UNLOCK_STEP_MS)
      })
    }
    await waitFor(() => expect(router.state.location.pathname).toBe('/app/przejazd'), {
      timeout: 5000,
    })
    expect(rentCalls).toEqual([1])
  })

  it('skips the delays when the user prefers reduced motion', async () => {
    stubReducedMotion(true)
    const { handlers } = rideAfterRent()
    server.use(...handlers)
    const { router } = renderUnlock()

    await setup().click(await confirmButton())

    await waitFor(() => expect(router.state.location.pathname).toBe('/app/przejazd'), {
      timeout: 2000,
    })
  })

  it('offers a top-up when the balance is too low and shows no steps', async () => {
    server.use(
      rentFails(409, 'BRAK_SRODKOW', 'Niewystarczające środki na koncie. Wymagane: 2,99 zł.'),
    )
    const { router } = renderUnlock()

    await setup().click(await confirmButton())

    const alert = await screen.findByRole('alert')
    expect(
      within(alert).getByText('Niewystarczające środki na koncie. Wymagane: 2,99 zł.'),
    ).toBeVisible()
    expect(within(alert).getByRole('link', { name: 'Doładuj portfel' })).toHaveAttribute(
      'href',
      '/app/portfel?next=/app/odblokuj/1',
    )
    expect(screen.queryByText(/Zrobione:/)).toBeNull()
    expect(router.state.location.pathname).toBe('/app/odblokuj/1')
    expect(await confirmButton()).toBeEnabled()
  })

  it('shows other conflicts inline without a top-up link', async () => {
    server.use(rentFails(409, 'NIEDOSTEPNA', 'Ta hulajnoga została właśnie wynajęta.'))
    renderUnlock()

    await setup().click(await confirmButton())

    const alert = await screen.findByRole('alert')
    expect(within(alert).getByText('Ta hulajnoga została właśnie wynajęta.')).toBeVisible()
    expect(within(alert).queryByRole('link')).toBeNull()
  })

  it('refetches the active ride on a 409 AKTYWNY_PRZEJAZD and redirects to the ride', async () => {
    let rented = false
    const ride = rideFixture({ id: 7 })
    server.use(
      http.get('/api/rides/active', () =>
        rented ? HttpResponse.json(ride) : new HttpResponse(null, { status: 204 }),
      ),
      http.post('/api/scooters/:id/rent', () => {
        rented = true
        return apiError(409, 'AKTYWNY_PRZEJAZD', 'Masz już aktywny przejazd.')
      }),
    )
    const { router } = renderUnlock()

    await setup().click(await confirmButton())

    await waitFor(() => expect(router.state.location.pathname).toBe('/app/przejazd'), {
      timeout: 5000,
    })
  })
})
