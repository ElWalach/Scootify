import { http, HttpResponse } from 'msw'
import type { AdminDashboard, AdminScooter, DashboardReport } from '../../../api/admin/dashboard'
import { scooterFixture, pageOf } from '../catalog'

/** Numbers follow the Figma reference (admin-01-dashboard.png), so tests can assert the printed values. */
export const dashboardFixture = (over: Partial<AdminDashboard> = {}): AdminDashboard => ({
  kpi: {
    wUzyciu: 184,
    dostepne: 862,
    wSerwisie: 47,
    doNaladowania: 93,
    zarezerwowane: 2,
    przychodDzis: 18420,
    przychodWczoraj: 17311,
    noweZgloszeniaDzis: 8,
    krytyczneBaterie: 23,
  },
  rozkladStatusow: [
    { status: 'dostepna', liczba: 862 },
    { status: 'zarezerwowana', liczba: 2 },
    { status: 'w_uzyciu', liczba: 184 },
    { status: 'do_naladowania', liczba: 93 },
    { status: 'w_serwisie', liczba: 47 },
  ],
  biezaceZgloszenia: [
    {
      id: 7,
      hulajnoga: { id: 311, kodQr: 'SC-0311' },
      kategoria: 'hamulec',
      priorytet: 'pilne',
      utworzono: '2026-11-16T09:48:00',
    },
    {
      id: 6,
      hulajnoga: { id: 872, kodQr: 'SC-0872' },
      kategoria: 'bateria',
      priorytet: 'sredni',
      utworzono: '2026-11-16T09:35:00',
    },
    {
      id: 5,
      hulajnoga: { id: 125, kodQr: 'SC-0125' },
      kategoria: 'inne',
      priorytet: 'sredni',
      utworzono: '2026-11-16T08:00:00',
    },
    {
      id: 4,
      hulajnoga: { id: 640, kodQr: 'SC-0640' },
      kategoria: 'oswietlenie',
      priorytet: 'niski',
      utworzono: '2026-11-16T07:00:00',
    },
  ],
  ...over,
})

export const reportFromDashboard = (over: Partial<DashboardReport> = {}): DashboardReport => ({
  id: 1,
  hulajnoga: { id: 1, kodQr: 'SC-0001' },
  kategoria: 'inne',
  priorytet: 'niski',
  utworzono: '2026-11-16T07:00:00',
  ...over,
})

/** Admin fleet item: catalog scooter plus the admin-only columns. */
export const adminScooterFixture = (over: Partial<AdminScooter> = {}): AdminScooter => ({
  ...scooterFixture(),
  numerSeryjny: 'XM-2024-0427',
  dataZakupu: '2024-05-01',
  online: true,
  ostatniPrzejazd: null,
  otwarteZgloszenia: 0,
  ...over,
})

/**
 * Fleet for the live map. Covers every pin variant (available, reserved, in use, low battery, fault) and both
 * filters: SC-0125 and SC-0500 have open reports ("Usterki"), SC-0640 and SC-0872 have battery < 20 %.
 */
export const adminScootersFixture: AdminScooter[] = [
  adminScooterFixture(),
  adminScooterFixture({
    id: 2,
    kodQr: 'SC-0311',
    status: 'w_uzyciu',
    bateria: 64,
    szerokosc: 50.0605,
    dlugosc: 19.9391,
  }),
  adminScooterFixture({
    id: 3,
    kodQr: 'SC-0158',
    status: 'zarezerwowana',
    bateria: 91,
    szerokosc: 50.0629,
    dlugosc: 19.9352,
  }),
  adminScooterFixture({
    id: 4,
    kodQr: 'SC-0872',
    status: 'do_naladowania',
    bateria: 12,
    szerokosc: 50.0512,
    dlugosc: 19.9449,
  }),
  adminScooterFixture({
    id: 5,
    kodQr: 'SC-0125',
    status: 'w_serwisie',
    bateria: 35,
    szerokosc: 50.0587,
    dlugosc: 19.9411,
    otwarteZgloszenia: 1,
  }),
  adminScooterFixture({
    id: 6,
    kodQr: 'SC-0640',
    status: 'dostepna',
    bateria: 15,
    szerokosc: 50.0644,
    dlugosc: 19.9298,
  }),
  adminScooterFixture({
    id: 7,
    kodQr: 'SC-0500',
    status: 'dostepna',
    bateria: 70,
    szerokosc: 50.0633,
    dlugosc: 19.9466,
    otwarteZgloszenia: 1,
  }),
]

/** Happy-path handlers for the admin dashboard. `server.use(...adminDashboardHandlers)` then override per test. */
export const adminDashboardHandlers = [
  http.get('/api/admin/dashboard', () => HttpResponse.json(dashboardFixture())),
  http.get('/api/admin/scooters', () => HttpResponse.json(pageOf(adminScootersFixture))),
]
