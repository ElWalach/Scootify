import { http, HttpResponse } from 'msw'
import type { RideHistoryItem, RideHistorySummary, RidePeriod } from '../../api/rideHistory'

/** Fixtures for `GET /api/me/rides` (docs/api.md "My account"). Dates of "today"/"yesterday" are relative. */

/** Local ISO time `yyyy-MM-ddTHH:mm:00` for `daysAgo` days before now (no UTC offset, like the backend). */
export function isoAt(daysAgo: number, time: string): string {
  const d = new Date()
  d.setDate(d.getDate() - daysAgo)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${time}:00`
}

export const rideHistoryFixture = (over: Partial<RideHistoryItem> = {}): RideHistoryItem => ({
  id: 41,
  rozpoczecie: '2026-11-12T09:05:00',
  zakonczenie: '2026-11-12T09:14:00',
  czasSek: 540,
  dystansKm: 1.8,
  koszt: 8.3,
  oplataDodatkowa: 0,
  status: 'zakonczony',
  hulajnoga: { id: 3, kodQr: 'SC-0003' },
  skad: 'Podgórze',
  dokad: 'Poza strefą',
  ...over,
})

/** Same arithmetic as the backend: `km` one decimal, `kwota` = koszt + oplataDodatkowa, two decimals. */
export function summarizeRides(items: RideHistoryItem[]): RideHistorySummary {
  const km = items.reduce((sum, r) => sum + r.dystansKm, 0)
  const kwota = items.reduce((sum, r) => sum + r.koszt + r.oplataDodatkowa, 0)
  return {
    liczba: items.length,
    km: Math.round(km * 10) / 10,
    kwota: Math.round(kwota * 100) / 100,
  }
}

/**
 * Rides of the default account per period, built on each call so "today"/"yesterday" follow the (possibly faked)
 * clock. "Ten miesiąc" has rides on two days today and one penalty. Dates are fixed for the older rides.
 */
export function defaultRidesByPeriod(): Record<RidePeriod, RideHistoryItem[]> {
  const ten = [
    rideHistoryFixture({
      id: 44,
      rozpoczecie: isoAt(0, '08:12'),
      zakonczenie: isoAt(0, '08:26'),
      czasSek: 840,
      dystansKm: 3.1,
      koszt: 11.25,
      skad: 'Kazimierz',
      dokad: 'Rynek Główny',
      hulajnoga: { id: 1, kodQr: 'SC-0427' },
    }),
    rideHistoryFixture({
      id: 43,
      rozpoczecie: isoAt(1, '17:40'),
      zakonczenie: isoAt(1, '18:02'),
      czasSek: 1320,
      dystansKm: 5.4,
      koszt: 15.97,
      skad: 'AGH',
      dokad: 'Bronowice',
      hulajnoga: { id: 2, kodQr: 'SC-0311' },
    }),
    rideHistoryFixture({ id: 41 }),
    rideHistoryFixture({
      id: 40,
      rozpoczecie: '2026-11-10T19:22:00',
      zakonczenie: '2026-11-10T19:53:00',
      czasSek: 1860,
      dystansKm: 8.2,
      koszt: 21.28,
      oplataDodatkowa: 10,
      skad: 'Rynek',
      dokad: 'Nowa Huta',
      hulajnoga: { id: 4, kodQr: 'SC-0872' },
    }),
  ]
  const previous = [
    rideHistoryFixture({
      id: 30,
      rozpoczecie: '2026-10-21T12:00:00',
      zakonczenie: '2026-10-21T12:10:00',
      czasSek: 600,
      dystansKm: 2,
      koszt: 4.5,
      skad: 'Krowodrza',
      dokad: 'Dworzec Główny',
    }),
  ]
  return { ten_miesiac: ten, poprzedni_miesiac: previous, wszystkie: [...ten, ...previous] }
}

/** `n` distinct rides, one per day going back, for pagination tests. Start and end agree with `czasSek`. */
export const manyRidesFixture = (n: number): RideHistoryItem[] =>
  Array.from({ length: n }, (_, i) =>
    rideHistoryFixture({
      id: 1000 + i,
      rozpoczecie: isoAt(i + 2, '10:00'),
      zakonczenie: isoAt(i + 2, '10:09'),
      czasSek: 540,
    }),
  )

/**
 * `GET /api/me/rides` with `okres`/`strona`/`liczba` paging and a summary over the whole period. Pass custom
 * `periods` per test; `onRequest` records the query the page sends.
 */
export const rideHistoryHandler = (
  periods: Partial<Record<RidePeriod, RideHistoryItem[]>> = {},
  onRequest?: (query: { okres: string | null; strona: number; liczba: number }) => void,
) =>
  http.get('/api/me/rides', ({ request }) => {
    const url = new URL(request.url)
    const okres = (url.searchParams.get('okres') ?? 'ten_miesiac') as RidePeriod
    const strona = Number(url.searchParams.get('strona') ?? 1)
    const liczba = Number(url.searchParams.get('liczba') ?? 20)
    onRequest?.({ okres: url.searchParams.get('okres'), strona, liczba })
    const all = periods[okres] ?? defaultRidesByPeriod()[okres] ?? []
    return HttpResponse.json({
      elementy: all.slice((strona - 1) * liczba, strona * liczba),
      strona,
      liczba,
      razem: all.length,
      podsumowanie: summarizeRides(all),
    })
  })

/** Happy-path default handler, shared by the app test setup. */
export const rideHistoryHandlers = [rideHistoryHandler()]
