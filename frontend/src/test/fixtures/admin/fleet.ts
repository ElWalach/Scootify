import { http, HttpResponse } from 'msw'
import type {
  AdminModel,
  AdminScooter,
  AdminZone,
  ScooterHistoryEntry,
} from '../../../api/admin/fleet'
import { pageOf } from '../catalog'

/** Fixtures for `/api/admin/scooters*` and lookups (docs/api.md "Admin – fleet"). */

export const adminScooterFixture = (over: Partial<AdminScooter> = {}): AdminScooter => ({
  id: 311,
  kodQr: 'SC-0311',
  status: 'w_serwisie',
  bateria: 45,
  szerokosc: 50.0461,
  dlugosc: 19.9496,
  zasiegKm: 13.5,
  model: { id: 1, producent: 'Scootify', nazwa: 'S2', maxPredkosc: 25 },
  strefa: { id: 1, nazwa: 'Centrum', typ: 'parkowanie' },
  numerSeryjny: 'SN-2026-88412',
  dataZakupu: '2026-03-14',
  online: true,
  ostatniPrzejazd: '2026-11-30T08:26:00',
  otwarteZgloszenia: 1,
  ...over,
})

export const adminScootersFixture: AdminScooter[] = [
  adminScooterFixture({
    id: 427,
    kodQr: 'SC-0427',
    status: 'dostepna',
    bateria: 82,
    model: { id: 2, producent: 'Segway', nazwa: 'Ninebot Max G30', maxPredkosc: 25 },
    strefa: { id: 2, nazwa: 'Kazimierz', typ: 'popyt' },
    ostatniPrzejazd: null,
    otwarteZgloszenia: 0,
  }),
  adminScooterFixture(),
  adminScooterFixture({
    id: 872,
    kodQr: 'SC-0872',
    status: 'do_naladowania',
    bateria: 12,
    strefa: { id: 2, nazwa: 'Kazimierz', typ: 'popyt' },
  }),
]

export const adminModelsFixture: AdminModel[] = [
  { id: 1, producent: 'Scootify', nazwa: 'S2', maxPredkosc: 25, zasiegKm: 30 },
  { id: 2, producent: 'Segway', nazwa: 'Ninebot Max G30', maxPredkosc: 25, zasiegKm: 65 },
]

export const adminZonesFixture: AdminZone[] = [
  {
    id: 1,
    nazwa: 'Centrum',
    typ: 'parkowanie',
    wielokat: [
      [50.06, 19.93],
      [50.07, 19.94],
      [50.06, 19.95],
    ],
    liczbaHulajnog: 3,
  },
  {
    id: 2,
    nazwa: 'Kazimierz',
    typ: 'popyt',
    wielokat: [
      [50.05, 19.94],
      [50.05, 19.95],
      [50.04, 19.95],
    ],
    liczbaHulajnog: 1,
  },
]

export const historyFixture: ScooterHistoryEntry[] = [
  {
    id: 31,
    zStatusu: 'dostepna',
    naStatus: 'w_serwisie',
    zmienil: { id: 1, login: 'admin' },
    notatka: 'Wymiana hamulca',
    zmieniono: '2026-11-16T10:00:00',
  },
  {
    id: 12,
    zStatusu: null,
    naStatus: 'dostepna',
    zmienil: null,
    notatka: 'Dodanie hulajnogi',
    zmieniono: '2026-05-01T09:00:00',
  },
]

/** Happy-path handlers. Tests override single endpoints with `server.use(...)`. */
export const fleetHandlers = [
  http.get('/api/admin/scooters', () => HttpResponse.json(pageOf(adminScootersFixture))),
  http.get('/api/admin/scooters/:id', ({ params }) =>
    Number(params.id) === 311
      ? HttpResponse.json(adminScooterFixture())
      : HttpResponse.json(
          { blad: { kod: 'NIE_ZNALEZIONO', komunikat: 'Nie znaleziono hulajnogi.', pola: {} } },
          { status: 404 },
        ),
  ),
  http.get('/api/admin/scooters/:id/history', () => HttpResponse.json(pageOf(historyFixture))),
  http.get('/api/admin/models', () => HttpResponse.json(adminModelsFixture)),
  http.get('/api/admin/zones', () => HttpResponse.json(adminZonesFixture)),
]
