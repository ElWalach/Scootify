import { HttpResponse, http } from 'msw'
import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { accountHandlers } from '../../test/fixtures/account'
import { loggedInAs } from '../../test/fixtures/auth'
import { catalogHandlers } from '../../test/fixtures/catalog'
import { activeRide, rideFixture } from '../../test/fixtures/rides'
import { rentFails, rentOk } from '../../test/fixtures/rideFlow'
import { renderApp } from '../../test/render'
import { server } from '../../test/server'

vi.mock('react-leaflet', () => import('../../test/mockReactLeaflet'))

/** Active ride answers `204` until the rent succeeded, then the ride (stateful like the API). */
const rideAfterRent = () => {
  let rented = false
  const ride = rideFixture({ id: 7 })
  return {
    ride,
    handlers: [
      http.get('/api/rides/active', () =>
        rented ? HttpResponse.json(ride) : new HttpResponse(null, { status: 204 }),
      ),
      rentOk(ride, () => {
        rented = true
      }),
    ],
  }
}

const renderUnlock = (route = '/app/odblokuj/1') => {
  server.use(...loggedInAs('klient'), ...catalogHandlers, ...accountHandlers)
  return renderApp(route)
}

/** Reduced motion is requested through matchMedia; jsdom has none by default. */
const stubReducedMotion = (matches: boolean) =>
  vi.stubGlobal('matchMedia', (query: string) => ({
    matches: matches && query === '(prefers-reduced-motion: reduce)',
    media: query,
  }))

const confirmButton = () => screen.findByRole('button', { name: 'Odblokuj hulajnogę' })

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('UnlockPage – preview', () => {
  it('shows the unlock fee, the minute rate and the balance before anything is sent', async () => {
    const rentCalls: number[] = []
    server.use(rentOk(rideFixture(), (id) => rentCalls.push(id)))
    renderUnlock()

    expect(await confirmButton()).toBeEnabled()
    expect(screen.getByText('SC-0427')).toBeInTheDocument()
    expect(screen.getByText(/^2,99\szł$/)).toBeInTheDocument()
    expect(screen.getByText(/^0,59\szł$/)).toBeInTheDocument()
    expect(screen.getByText(/^48,20\szł$/)).toBeInTheDocument()
    expect(rentCalls).toHaveLength(0)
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

  it('shows a not-found state for an unknown scooter', async () => {
    renderUnlock('/app/odblokuj/99')
    expect(await screen.findByRole('heading', { name: 'Nie znaleziono hulajnogi' })).toBeVisible()
    expect(screen.getByRole('link', { name: 'Wpisz inny kod' })).toHaveAttribute(
      'href',
      '/app/odblokuj',
    )
  })

  it('sends a user with a running ride to the ride screen', async () => {
    server.use(...activeRide(rideFixture()))
    const { router } = renderUnlock()
    await waitFor(() => expect(router.state.location.pathname).toBe('/app/przejazd'))
  })
})

describe('UnlockPage – unlock', () => {
  it('rents once, runs the steps and then opens the ride', async () => {
    const { handlers } = rideAfterRent()
    const rentCalls: number[] = []
    server.use(
      ...handlers,
      rentOk(rideFixture(), (id) => rentCalls.push(id)),
    )
    const { router } = renderUnlock()

    const button = await confirmButton()
    await userEvent.dblClick(button)

    expect(await screen.findByRole('heading', { level: 1, name: 'Odblokowywanie…' })).toBeVisible()
    expect(
      await screen.findByText('Zrobione: Połączono z pojazdem', {}, { timeout: 4000 }),
    ).toBeInTheDocument()
    await waitFor(() => expect(router.state.location.pathname).toBe('/app/przejazd'), {
      timeout: 6000,
    })
    expect(rentCalls).toEqual([1])
    expect(await screen.findByRole('heading', { level: 1, name: 'Aktywny przejazd' })).toBeVisible()
  }, 15_000)

  it('skips the delays when the user prefers reduced motion', async () => {
    stubReducedMotion(true)
    const { handlers } = rideAfterRent()
    server.use(...handlers)
    const { router } = renderUnlock()

    await userEvent.click(await confirmButton())

    await waitFor(() => expect(router.state.location.pathname).toBe('/app/przejazd'), {
      timeout: 1500,
    })
  })

  it('offers a top-up when the balance is too low and shows no steps', async () => {
    server.use(
      rentFails(409, 'BRAK_SRODKOW', 'Niewystarczające środki na koncie. Wymagane: 2,99 zł.'),
    )
    const { router } = renderUnlock()

    await userEvent.click(await confirmButton())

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

    await userEvent.click(await confirmButton())

    const alert = await screen.findByRole('alert')
    expect(within(alert).getByText('Ta hulajnoga została właśnie wynajęta.')).toBeVisible()
    expect(within(alert).queryByRole('link')).toBeNull()
  })
})
