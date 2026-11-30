import { http, HttpResponse } from 'msw'
import type { Ride } from '../../api/rides'
import { scooterFixture } from './catalog'

/** A running ride (docs/api.md `Ride`, issue #21 `GET /api/rides/active`). */
export const rideFixture = (over: Partial<Ride> = {}): Ride => ({
  id: 7,
  hulajnoga: scooterFixture({ status: 'w_uzyciu' }),
  status: 'aktywny',
  rozpoczecie: '2026-05-01T12:00:00',
  zakonczenie: null,
  czasSek: 125,
  dystansKm: 0.5,
  koszt: 0,
  kosztBiezacy: 3.58,
  oplataDodatkowa: 0,
  start: { szerokosc: 50.0617, dlugosc: 19.9373 },
  koniec: null,
  ...over,
})

/** No active ride (`204`) and a successful reserve / cancel-reservation. Override per test with `server.use`. */
export const ridesHandlers = [
  http.get('/api/rides/active', () => new HttpResponse(null, { status: 204 })),
  http.post('/api/scooters/:id/reserve', ({ params }) =>
    HttpResponse.json({
      hulajnoga: scooterFixture({ id: Number(params.id), status: 'zarezerwowana' }),
      zarezerwowanaDo: '2026-05-01T12:10:00',
    }),
  ),
  http.delete('/api/scooters/:id/reserve', () => new HttpResponse(null, { status: 204 })),
]

/** `GET /api/rides/active` returns the given ride. */
export const activeRide = (ride: Ride = rideFixture()) => [
  http.get('/api/rides/active', () => HttpResponse.json(ride)),
]
