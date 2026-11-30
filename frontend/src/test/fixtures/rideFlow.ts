import { http, HttpResponse } from 'msw'
import type { Ride, RideSummary } from '../../api/rides'
import { scootersFixture } from './catalog'
import { rideFixture } from './rides'

/**
 * Ride flow fixtures (docs/api.md "Rides" and "Scooter catalog"): unlock by code, rent, pause/resume, end.
 * Values are fixed; no test depends on the real clock.
 */

/** A finished ride that ended out of zone: `razem = 3 + 8 × 0,50 + 20 = 27`, saldo 48,20 → 21,20. */
export const rideSummaryFixture = (over: Partial<RideSummary> = {}): RideSummary => ({
  przejazd: rideFixture({
    id: 7,
    status: 'zakonczony',
    zakonczenie: '2026-05-01T12:08:00',
    czasSek: 480,
    dystansKm: 2,
    koszt: 7,
    kosztBiezacy: undefined,
    oplataDodatkowa: 20,
    koniec: { szerokosc: 50.0701, dlugosc: 19.9102 },
  }),
  rozliczenie: {
    odblokowanie: 3,
    minuty: 8,
    stawka: 0.5,
    zPakietu: 0,
    rabat: 0,
    oplataDodatkowa: 20,
    razem: 27,
  },
  saldoPo: 21.2,
  pozaStrefa: true,
  ...over,
})

/** A paused ride (`wstrzymany`), as returned by `POST /api/rides/{id}/pause`. */
export const pausedRideFixture = (over: Partial<Ride> = {}): Ride =>
  rideFixture({ status: 'wstrzymany', czasSek: 200, kosztBiezacy: 4.77, ...over })

/** `GET /api/scooters?q=` – prefix match on `kodQr` (case-insensitive), like the API. */
export const scooterSearchHandler = http.get('/api/scooters', ({ request }) => {
  const q = (new URL(request.url).searchParams.get('q') ?? '').toUpperCase()
  const elementy = scootersFixture.filter((s) => s.kodQr.toUpperCase().startsWith(q))
  return HttpResponse.json({ elementy, strona: 1, liczba: 100, razem: elementy.length })
})

/** `POST /api/scooters/{id}/rent` → `201` with the ride. `onCall` records each request. */
export const rentOk = (ride: Ride = rideFixture(), onCall?: (scooterId: number) => void) =>
  http.post('/api/scooters/:id/rent', ({ params }) => {
    onCall?.(Number(params.id))
    return HttpResponse.json(ride, { status: 201 })
  })

/** `POST /api/scooters/{id}/rent` → an error envelope (e.g. `409 BRAK_SRODKOW`). */
export const rentFails = (status: number, kod: string, komunikat: string) =>
  http.post('/api/scooters/:id/rent', () =>
    HttpResponse.json({ blad: { kod, komunikat, pola: {} } }, { status }),
  )

/** `POST /api/rides/{id}/end` → `200` with the summary. */
export const endOk = (summary: RideSummary = rideSummaryFixture(), onCall?: () => void) =>
  http.post('/api/rides/:id/end', () => {
    onCall?.()
    return HttpResponse.json(summary)
  })

/** `POST /api/rides/{id}/end` → an error envelope. */
export const endFails = (status: number, kod: string, komunikat: string) =>
  http.post('/api/rides/:id/end', () =>
    HttpResponse.json({ blad: { kod, komunikat, pola: {} } }, { status }),
  )

/** `POST /api/rides/{id}/pause` and `/resume` → `200` with the updated ride. */
export const pauseOk = (ride: Ride = pausedRideFixture()) =>
  http.post('/api/rides/:id/pause', () => HttpResponse.json(ride))

export const resumeOk = (ride: Ride = rideFixture()) =>
  http.post('/api/rides/:id/resume', () => HttpResponse.json(ride))

/** `POST /api/rides/{id}/pause` → `409 KONFLIKT` (already finished or paused). */
export const pauseConflict = () =>
  http.post('/api/rides/:id/pause', () =>
    HttpResponse.json(
      { blad: { kod: 'KONFLIKT', komunikat: 'Przejazd jest już zakończony.', pola: {} } },
      { status: 409 },
    ),
  )
