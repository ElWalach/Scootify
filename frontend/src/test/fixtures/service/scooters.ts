import { http, HttpResponse } from 'msw'
import type { ScooterDetail, ScooterReport } from '../../../api/service/scooters'
import { apiError } from '../auth'
import { serviceTaskFixture, taskScooterFixture } from './tasks'

/** Scooter of the on-site screen (docs/api.md "ScooterDetail"); the card of service-03 reads "Scootify S3 · bateria 4%". */
export const scooterDetailFixture = (over: Partial<ScooterDetail> = {}): ScooterDetail => ({
  id: 3,
  kodQr: 'SC-0203',
  status: 'do_naladowania',
  bateria: 4,
  szerokosc: 50.0655,
  dlugosc: 19.9405,
  model: { id: 1, producent: 'Scootify', nazwa: 'S3' },
  strefa: { id: 2, nazwa: 'Bronowice' },
  zadania: [
    serviceTaskFixture({
      id: 12,
      typ: 'bateria',
      hulajnoga: taskScooterFixture({ id: 3, kodQr: 'SC-0203', bateria: 4 }),
    }),
  ],
  zgloszenia: [],
  ...over,
})

export const scooterReportFixture = (over: Partial<ScooterReport> = {}): ScooterReport => ({
  id: 7,
  kategoria: 'hamulec',
  opis: 'Hamulec piszczy',
  priorytet: 'wysoki',
  status: 'przypisane',
  niezdatna: true,
  przypisany: { id: 8, imieNazwisko: 'Adam Serwis' },
  utworzono: '2026-12-05T07:40:00',
  ...over,
})

/** Scooter codes the happy-path lookup knows; anything else is `404 NIE_ZNALEZIONO`. */
const KNOWN_CODES = ['SC-0203']

/** Happy-path handlers for the on-site actions (`by-code`, `battery-swap`, `pickup`). */
export const serviceScooterHandlers = [
  http.get('/api/service/scooters/by-code/:kodQr', ({ params }) => {
    const kodQr = String(params.kodQr)
    if (!KNOWN_CODES.includes(kodQr)) {
      return apiError(404, 'NIE_ZNALEZIONO', 'Nie znaleziono hulajnogi o tym kodzie QR.')
    }
    return HttpResponse.json(scooterDetailFixture({ kodQr }))
  }),
  http.post('/api/service/scooters/:id/battery-swap', () =>
    HttpResponse.json(scooterDetailFixture({ bateria: 100, status: 'dostepna', zadania: [] })),
  ),
  http.post('/api/service/scooters/:id/pickup', () =>
    HttpResponse.json(scooterDetailFixture({ status: 'w_serwisie' })),
  ),
]
