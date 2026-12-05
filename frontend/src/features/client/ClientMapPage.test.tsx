import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import type { RequestHandler } from 'msw'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { formatPLN } from '../../lib/format'
import {
  catalogHandlers,
  pageOf,
  pricingFixture,
  scooterFixture,
} from '../../test/fixtures/catalog'
import { apiError, loggedInAs } from '../../test/fixtures/auth'
import { activeRide, ridesHandlers } from '../../test/fixtures/rides'
import { renderApp } from '../../test/render'
import { server } from '../../test/server'
import { expectNoAxeViolations } from '../../test/a11y'
import { mockViewport } from '../../test/matchMedia'

vi.mock('react-leaflet', () => import('../../test/mockReactLeaflet'))

// Deliberately NOT in distance order – the (mock) server sorts them like `sort=odleglosc`.
const nearby = [
  scooterFixture({ id: 2, kodQr: 'SC-0311', bateria: 64, odleglosc: 240 }),
  scooterFixture({ id: 3, kodQr: 'SC-0158', bateria: 91, odleglosc: 310 }),
  scooterFixture({ id: 1, kodQr: 'SC-0427', bateria: 82, odleglosc: 120 }),
]

function setup(scooters = nearby, onScooters?: (url: URL) => void, extra: RequestHandler[] = []) {
  server.use(
    ...extra,
    ...loggedInAs('klient'),
    http.get('/api/scooters', ({ request }) => {
      const url = new URL(request.url)
      onScooters?.(url)
      const min = Number(url.searchParams.get('bateriaOd') ?? 0)
      const sorted = scooters
        .filter((s) => s.bateria >= min)
        .sort((a, b) => (a.odleglosc ?? 0) - (b.odleglosc ?? 0))
      return HttpResponse.json(pageOf(sorted))
    }),
    ...catalogHandlers.filter((h) => !String(h.info.path).startsWith('/api/scooters')),
    ...ridesHandlers,
  )
  return renderApp('/app')
}

const cards = () => within(screen.getByRole('region', { name: 'W pobliżu' })).getAllByRole('button')

afterEach(() => {
  vi.restoreAllMocks()
})

/** Text with no-break spaces (pl-PL formatting) turned into plain ones. */
const plain = (text: string | null) => (text ?? '').replace(/\u00a0/g, ' ')

/** Jump the clock `ms` ahead; the component's 1 s tick then picks it up. */
function timeTravel(ms: number) {
  const now = Date.now()
  vi.spyOn(Date, 'now').mockReturnValue(now + ms)
}

describe('ClientMapPage', () => {
  it('lists nearby scooters sorted by distance and polls around the fallback location', async () => {
    let url: URL | undefined
    setup(nearby, (u) => (url = u))

    expect(await screen.findByRole('heading', { name: 'W pobliżu: 3 hulajnogi' })).toBeVisible()
    expect(cards().map((c) => plain(c.textContent))).toEqual([
      'SC-042782% · 120 m',
      'SC-031164% · 240 m',
      'SC-015891% · 310 m',
    ])
    expect(screen.getByText('Strefa: Rynek Główny')).toBeVisible()
    expect(screen.getByRole('link', { name: 'Skanuj QR i jedź' })).toHaveAttribute(
      'href',
      '/app/odblokuj',
    )
    expect(screen.getByRole('link', { name: 'Twój profil' })).toHaveAttribute('href', '/app/profil')

    const p = url!.searchParams
    expect(p.get('status')).toBe('dostepna')
    expect(p.get('sort')).toBe('odleglosc')
    expect(p.get('promien')).toBe('3000')
    expect(p.get('liczba')).toBe('100')
    expect(p.get('lat')).toBe('50.0614') // Kraków Rynek – no geolocation in jsdom
    expect(p.get('lng')).toBe('19.9372')
    expect(screen.getAllByRole('button', { name: /^Hulajnoga SC-/ })).toHaveLength(3)

    await expectNoAxeViolations()
  })

  it('changes the query for the battery filter and the QR-code search', async () => {
    const urls: URL[] = []
    setup(nearby, (u) => urls.push(u))
    await screen.findByText('W pobliżu: 3 hulajnogi')
    expect(urls.at(-1)?.searchParams.has('bateriaOd')).toBe(false)

    await userEvent.click(screen.getByRole('button', { name: 'Bateria > 50%' }))
    await waitFor(() => expect(urls.at(-1)?.searchParams.get('bateriaOd')).toBe('50'))

    await userEvent.click(screen.getByRole('button', { name: 'Wszystkie' }))
    await waitFor(() => expect(urls.at(-1)?.searchParams.has('bateriaOd')).toBe(false))

    await userEvent.type(screen.getByRole('searchbox'), 'sc-04')
    await waitFor(() => expect(urls.at(-1)?.searchParams.get('q')).toBe('sc-04'))
  })

  it('"Najbliższe" shows only the 10 nearest', async () => {
    const many = Array.from({ length: 12 }, (_, i) =>
      scooterFixture({ id: i + 1, kodQr: `SC-${100 + i}`, odleglosc: (i + 1) * 10 }),
    )
    setup(many)
    await screen.findByText('W pobliżu: 12 hulajnóg')

    await userEvent.click(screen.getByRole('button', { name: 'Najbliższe' }))
    expect(await screen.findByText('W pobliżu: 10 hulajnóg')).toBeVisible()
    expect(cards()[0]).toHaveTextContent('SC-100')
    expect(screen.queryByText('SC-110')).not.toBeInTheDocument()
  })

  it('shows an empty state when nothing is nearby', async () => {
    setup([])
    expect(await screen.findByText('W pobliżu: 0 hulajnóg')).toBeVisible()
    expect(screen.getByText(/Brak dostępnych hulajnóg w pobliżu/)).toBeVisible()
  })

  it('shows an error with retry when the catalog fails', async () => {
    setup(nearby, undefined, [
      http.get('/api/scooters', () => apiError(500, 'BLAD_SERWERA', 'Błąd.')),
    ])
    expect(await screen.findByText('Nie udało się pobrać hulajnóg')).toBeVisible()
    server.use(http.get('/api/scooters', () => HttpResponse.json(pageOf(nearby))))
    await userEvent.click(screen.getByRole('button', { name: 'Spróbuj ponownie' }))
    expect(await screen.findByText('W pobliżu: 3 hulajnogi')).toBeVisible()
  })

  it('opens the details sheet with price, unlock fee and wallet balance', async () => {
    setup()
    await screen.findByText('W pobliżu: 3 hulajnogi')

    await userEvent.click(screen.getByRole('button', { name: /^SC-0311/ }))
    const sheet = await screen.findByRole('region', { name: 'Szczegóły hulajnogi' })
    expect(within(sheet).getByRole('heading', { name: 'Ninebot Max G30 · SC-0311' })).toBeVisible()
    expect(within(sheet).getByText('Rynek Główny · 240 m od Ciebie')).toBeVisible()
    expect(within(sheet).getByText('64%')).toBeVisible()
    expect(within(sheet).getByText('~53 km')).toBeVisible()
    await within(sheet).findByText(plain(formatPLN(pricingFixture[0].cena)))
    expect(
      within(sheet).getByText(plain(formatPLN(pricingFixture[0].oplataOdblokowanie))),
    ).toBeVisible()
    expect(within(sheet).getByText(plain(formatPLN(25)))).toBeVisible() // saldo of the logged-in client
    expect(within(sheet).getByRole('link', { name: 'Odblokuj hulajnogę' })).toHaveAttribute(
      'href',
      '/app/odblokuj/2',
    )

    await userEvent.click(screen.getByRole('button', { name: 'Wróć do mapy' }))
    expect(await screen.findByRole('region', { name: 'W pobliżu' })).toBeVisible()
  })

  it('opens the details sheet from a map pin', async () => {
    setup()
    await userEvent.click(await screen.findByRole('button', { name: /^Hulajnoga SC-0158/ }))
    expect(await screen.findByRole('heading', { name: /SC-0158/ })).toBeVisible()
  })

  it('reserves a scooter, counts down and cancels the reservation', async () => {
    const deleted: string[] = []
    setup()
    server.use(
      http.delete('/api/scooters/:id/reserve', ({ params }) => {
        deleted.push(String(params.id))
        return new HttpResponse(null, { status: 204 })
      }),
    )
    await userEvent.click(await screen.findByRole('button', { name: /^SC-0427/ }))
    await userEvent.click(await screen.findByRole('button', { name: 'Zarezerwuj 10 min' }))

    const timer = await screen.findByRole('timer')
    expect(timer).toHaveTextContent('Rezerwacja wygaśnie za 10:00')

    timeTravel(65_000)
    await waitFor(() => expect(timer).toHaveTextContent('Rezerwacja wygaśnie za 08:55'), {
      timeout: 3000,
    })

    await userEvent.click(screen.getByRole('button', { name: 'Anuluj rezerwację' }))
    await waitFor(() => expect(deleted).toEqual(['1']))
    expect(await screen.findByRole('button', { name: 'Zarezerwuj 10 min' })).toBeVisible()
    expect(screen.queryByRole('timer')).not.toBeInTheDocument()
  })

  it('releases the reservation locally when the countdown ends', async () => {
    setup()
    await userEvent.click(await screen.findByRole('button', { name: /^SC-0427/ }))
    await userEvent.click(await screen.findByRole('button', { name: 'Zarezerwuj 10 min' }))
    await screen.findByRole('timer')

    timeTravel(10 * 60_000 + 1000)
    await waitFor(() => expect(screen.queryByRole('timer')).not.toBeInTheDocument(), {
      timeout: 3000,
    })
    expect(screen.getByRole('button', { name: 'Zarezerwuj 10 min' })).toBeVisible()
  })

  it('shows the server message when the reservation is refused', async () => {
    setup()
    server.use(
      http.post('/api/scooters/:id/reserve', () =>
        apiError(409, 'AKTYWNA_REZERWACJA', 'Masz już aktywną rezerwację.'),
      ),
    )
    await userEvent.click(await screen.findByRole('button', { name: /^SC-0427/ }))
    await userEvent.click(await screen.findByRole('button', { name: 'Zarezerwuj 10 min' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Masz już aktywną rezerwację.')
    expect(screen.queryByRole('timer')).not.toBeInTheDocument()
  })

  it('redirects to the active ride', async () => {
    const { router } = setup(nearby, undefined, activeRide())
    await waitFor(() => expect(router.state.location.pathname).toBe('/app/przejazd'))
    expect(await screen.findByRole('heading', { name: 'Aktywny przejazd' })).toBeVisible()
  })
})

describe('ClientMapPage on desktop and tablet', () => {
  it('desktop: the list and the details live in a side panel beside the map, with no dialog', async () => {
    mockViewport(1440)
    setup()

    const list = await screen.findByRole('region', { name: 'W pobliżu' })
    expect(within(list).getByRole('link', { name: 'Skanuj QR i jedź' })).toHaveAttribute(
      'href',
      '/app/odblokuj',
    )
    expect(screen.getByRole('searchbox')).toBeVisible()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()

    await userEvent.click(await within(list).findByRole('button', { name: /^SC-0427/ }))
    const details = await screen.findByRole('region', { name: 'Szczegóły hulajnogi' })
    expect(within(details).getByRole('link', { name: 'Odblokuj hulajnogę' })).toBeVisible()
    expect(screen.getByRole('button', { name: 'Wróć do mapy' })).toBeVisible()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()

    await expectNoAxeViolations()
  })

  it('tablet: the details open as a dialog over the map', async () => {
    mockViewport(800)
    setup()

    await userEvent.click(await screen.findByRole('button', { name: /^SC-0427/ }))
    const dialog = await screen.findByRole('dialog', { name: 'Szczegóły hulajnogi' })
    expect(within(dialog).getByRole('button', { name: 'Zarezerwuj 10 min' })).toBeVisible()
    expect(screen.queryByRole('button', { name: 'Wróć do mapy' })).not.toBeInTheDocument()

    await expectNoAxeViolations()
  })
})
