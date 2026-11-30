import { http, HttpResponse } from 'msw'
import type { Page, Pricing, Scooter, Stats, Zone } from '../../api/types'

/** Realistic fixtures matching the seeded dev DB (docs/api.md shapes). Reuse in tests instead of re-inventing. */
export const scooterFixture = (over: Partial<Scooter> = {}): Scooter => ({
  id: 1,
  kodQr: 'SC-0427',
  status: 'dostepna',
  bateria: 82,
  szerokosc: 50.0617,
  dlugosc: 19.9373,
  zasiegKm: 53.3,
  model: { id: 2, producent: 'Segway', nazwa: 'Ninebot Max G30', maxPredkosc: 25 },
  strefa: { id: 1, nazwa: 'Rynek Główny', typ: 'parkowanie' },
  ...over,
})

export const scootersFixture: Scooter[] = [
  scooterFixture(),
  scooterFixture({ id: 2, kodQr: 'SC-0311', bateria: 64, szerokosc: 50.0605, dlugosc: 19.9391 }),
  scooterFixture({ id: 3, kodQr: 'SC-0158', bateria: 91, szerokosc: 50.0629, dlugosc: 19.9352 }),
  scooterFixture({
    id: 4,
    kodQr: 'SC-0872',
    bateria: 12,
    status: 'do_naladowania',
    szerokosc: 50.0512,
    dlugosc: 19.9449,
  }),
]

export const pageOf = <T>(elementy: T[], strona = 1, liczba = 20): Page<T> => ({
  elementy,
  strona,
  liczba,
  razem: elementy.length,
})

export const pricingFixture: Pricing[] = [
  {
    id: 1,
    nazwa: 'Na minutę',
    typ: 'minutowy',
    cena: 0.59,
    oplataOdblokowanie: 2.99,
    minuty: null,
    waznoscDni: null,
    opis: '+ 2,99 zł za odblokowanie',
    cechy: ['Płacisz tylko za przejazd', 'Bez zobowiązań', 'Płatność z portfela'],
    wyrozniony: false,
  },
  {
    id: 2,
    nazwa: 'Pakiet 60 min',
    typ: 'pakiet',
    cena: 29.99,
    oplataOdblokowanie: 0,
    minuty: 60,
    waznoscDni: 30,
    opis: 'Ważny 30 dni',
    cechy: ['60 minut jazdy', 'Darmowe odblokowania', 'Oszczędzasz do 20%'],
    wyrozniony: true,
  },
  {
    id: 3,
    nazwa: 'Abonament',
    typ: 'abonament',
    cena: 99,
    oplataOdblokowanie: 0,
    minuty: 30,
    waznoscDni: 30,
    opis: 'Odnawia się automatycznie',
    cechy: ['30 min dziennie w cenie', 'Priorytetowa rezerwacja', 'Rabat 10% na resztę'],
    wyrozniony: false,
  },
]

export const zonesFixture: Zone[] = [
  {
    id: 1,
    nazwa: 'Rynek Główny',
    typ: 'parkowanie',
    liczbaHulajnog: 12,
    wielokat: [
      [50.0632, 19.9352],
      [50.0632, 19.9395],
      [50.0602, 19.9395],
      [50.0602, 19.9352],
    ],
  },
  {
    id: 6,
    nazwa: 'Obszar działania – Kraków',
    typ: 'obszar',
    liczbaHulajnog: 50,
    wielokat: [
      [50.09, 19.88],
      [50.09, 20.06],
      [50.03, 20.06],
      [50.03, 19.88],
    ],
  },
]

export const statsFixture: Stats = { pojazdy: 50, dostepne: 37, ocena: 4.8 }

/** Default happy-path handlers for the public catalog. `server.use(...catalogHandlers)` then override per test. */
export const catalogHandlers = [
  http.get('/api/scooters', () => HttpResponse.json(pageOf(scootersFixture))),
  http.get('/api/scooters/:id', ({ params }) => {
    const s = scootersFixture.find((x) => x.id === Number(params.id))
    return s
      ? HttpResponse.json({
          ...s,
          numerSeryjny: 'SN-12345678',
          dataZakupu: '2025-03-01',
          online: true,
        })
      : HttpResponse.json(
          { blad: { kod: 'NIE_ZNALEZIONO', komunikat: 'Nie znaleziono hulajnogi.', pola: {} } },
          { status: 404 },
        )
  }),
  http.get('/api/pricing', () => HttpResponse.json(pricingFixture)),
  http.get('/api/zones', () => HttpResponse.json(zonesFixture)),
  http.get('/api/stats', () => HttpResponse.json(statsFixture)),
  http.post('/api/contact', () => HttpResponse.json({ id: 1 }, { status: 201 })),
]
