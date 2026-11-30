import { http, HttpResponse } from 'msw'
import type { Report, ScooterRef } from '../../api/reports'
import { pageOf } from './catalog'

export const reportFixture = (over: Partial<Report> = {}): Report => ({
  id: 7,
  hulajnoga: { id: 1, kodQr: 'SC-0427' },
  kategoria: 'hamulec',
  opis: 'Hamulec nie reaguje',
  niezdatna: false,
  priorytet: 'pilne',
  status: 'nowe',
  zdjecie: null,
  utworzono: '2026-11-12T09:05:00',
  ...over,
})

export const reportsFixture: Report[] = [
  reportFixture(),
  reportFixture({
    id: 5,
    hulajnoga: { id: 3, kodQr: 'SC-0158' },
    kategoria: 'bateria',
    opis: null,
    priorytet: 'sredni',
    status: 'w_naprawie',
    utworzono: '2026-11-01T18:30:00',
  }),
  reportFixture({
    id: 2,
    hulajnoga: { id: 2, kodQr: 'SC-0311' },
    kategoria: 'inne',
    priorytet: 'niski',
    status: 'rozwiazane',
    zdjecie: 'a1b2c3d4.jpg',
    utworzono: '2026-10-20T07:00:00',
  }),
]

export const lastScooterFixture: ScooterRef = { id: 1, kodQr: 'SC-0427' }

/** Happy-path handlers for the client side of "Fault reports". `server.use(...reportHandlers)` then override. */
export const reportHandlers = [
  http.get('/api/me/reports', () => HttpResponse.json(pageOf(reportsFixture))),
  http.get('/api/me/last-scooter', () => HttpResponse.json(lastScooterFixture)),
  http.post('/api/reports', async ({ request }) => {
    const body = (await request.json()) as Partial<Report> & { kodQr?: string }
    return HttpResponse.json(
      reportFixture({ kategoria: body.kategoria, opis: body.opis ?? null }),
      { status: 201 },
    )
  }),
  http.post('/api/reports/:id/photo', ({ params }) =>
    HttpResponse.json(reportFixture({ id: Number(params.id), zdjecie: 'f00d.png' })),
  ),
]
