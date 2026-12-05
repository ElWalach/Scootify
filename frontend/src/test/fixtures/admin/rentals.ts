import { http, HttpResponse } from 'msw'
import type { Rental } from '../../../api/admin/rentals'
import { pageOf } from '../catalog'

export const rentalFixture = (over: Partial<Rental> = {}): Rental => ({
  id: 931,
  numer: 'W-000931',
  klient: { id: 9, imieNazwisko: 'Jan Kowalski', email: 'jan@example.com' },
  hulajnoga: { id: 1, kodQr: 'SC-0427' },
  rozpoczecie: '2026-11-16T08:12:00',
  czasSek: 840,
  koszt: 11.25,
  status: 'zakonczony',
  ...over,
})

/** Rows of the design reference `admin-04-rentals` (numbers and statuses as drawn). */
export const rentalsFixture: Rental[] = [
  rentalFixture(),
  rentalFixture({
    id: 930,
    numer: 'W-000930',
    klient: { id: 10, imieNazwisko: 'Anna Wiśniewska', email: null },
    hulajnoga: { id: 2, kodQr: 'SC-0125' },
    rozpoczecie: '2026-11-16T08:05:00',
    czasSek: 1500,
    koszt: 0,
    status: 'aktywny',
  }),
  rentalFixture({
    id: 925,
    numer: 'W-000925',
    klient: { id: 11, imieNazwisko: 'Maria Lewandowska', email: 'maria@example.com' },
    hulajnoga: { id: 3, kodQr: 'SC-0555' },
    rozpoczecie: '2026-11-16T07:41:00',
    czasSek: 1320,
    koszt: 15.97,
    status: 'zakonczony',
  }),
  rentalFixture({
    id: 921,
    numer: 'W-000921',
    klient: { id: 12, imieNazwisko: 'Tomasz Wójcik', email: 'tomasz@example.com' },
    hulajnoga: { id: 4, kodQr: 'SC-0203' },
    rozpoczecie: '2026-11-16T07:30:00',
    czasSek: 1860,
    koszt: 21.28,
    status: 'nieoplacony',
  }),
  rentalFixture({
    id: 917,
    numer: 'W-000917',
    klient: { id: 13, imieNazwisko: 'Katarzyna Kamińska', email: null },
    hulajnoga: { id: 5, kodQr: 'SC-0640' },
    rozpoczecie: '2026-11-16T07:12:00',
    czasSek: 120,
    koszt: 0,
    status: 'anulowany',
  }),
]

/** Happy-path handler for `GET /api/admin/rentals` (returns the fixture as one page). */
export const rentalHandlers = [
  http.get('/api/admin/rentals', () => HttpResponse.json(pageOf(rentalsFixture))),
]
