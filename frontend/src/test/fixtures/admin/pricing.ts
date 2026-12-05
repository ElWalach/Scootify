import { http, HttpResponse } from 'msw'
import type { AdminPricing } from '../../../api/admin/pricing'
import type { AdminZone } from '../../../api/admin/zones'

/** Fixtures for `/api/admin/pricing` and `/api/admin/zones` (docs/api.md "Admin – pricing & zones"). */

// ── Pricing ──

export const adminPricingFixture = (over: Partial<AdminPricing> = {}): AdminPricing => ({
  id: 1,
  nazwa: 'Na minutę',
  typ: 'minutowy',
  cena: 0.59,
  oplataOdblokowanie: 2.99,
  minuty: null,
  waznoscDni: null,
  opis: null,
  cechy: ['Płacisz tylko za przejazd', 'Bez zobowiązań'],
  wyrozniony: false,
  aktywny: true,
  kolejnosc: 0,
  ...over,
})

/** Three tariffs: one per type, the package is featured, the subscription is switched off. */
export const adminPricingFixtures: AdminPricing[] = [
  adminPricingFixture(),
  adminPricingFixture({
    id: 2,
    nazwa: 'Pakiet 60 min',
    typ: 'pakiet',
    cena: 29.99,
    oplataOdblokowanie: 0,
    minuty: 60,
    waznoscDni: 30,
    opis: 'Ważny 30 dni',
    cechy: ['60 minut jazdy', 'Darmowe odblokowania'],
    wyrozniony: true,
    kolejnosc: 1,
  }),
  adminPricingFixture({
    id: 3,
    nazwa: 'Abonament',
    typ: 'abonament',
    cena: 99,
    oplataOdblokowanie: 0,
    minuty: null,
    waznoscDni: 30,
    cechy: ['Priorytetowa rezerwacja'],
    aktywny: false,
    kolejnosc: 2,
  }),
]

/** Happy path for the pricing endpoints: list, create/update echo the body, toggle echoes the entry. */
export const adminPricingHandlers = [
  http.get('/api/admin/pricing', () => HttpResponse.json(adminPricingFixtures)),
  http.post('/api/admin/pricing', async ({ request }) =>
    HttpResponse.json(
      { id: 99, ...((await request.json()) as Omit<AdminPricing, 'id'>) },
      { status: 201 },
    ),
  ),
  http.put('/api/admin/pricing/:id', async ({ request, params }) =>
    HttpResponse.json({
      id: Number(params.id),
      ...((await request.json()) as Omit<AdminPricing, 'id'>),
    }),
  ),
  http.patch('/api/admin/pricing/:id', async ({ request, params }) => {
    const { aktywny } = (await request.json()) as { aktywny: boolean }
    const entry = adminPricingFixtures.find((p) => p.id === Number(params.id))
    return entry
      ? HttpResponse.json({ ...entry, aktywny })
      : HttpResponse.json(
          { blad: { kod: 'NIE_ZNALEZIONO', komunikat: 'Nie znaleziono taryfy.', pola: {} } },
          { status: 404 },
        )
  }),
]

// ── Zones ──

export const adminZoneFixture = (over: Partial<AdminZone> = {}): AdminZone => ({
  id: 1,
  nazwa: 'Rynek Główny',
  typ: 'parkowanie',
  wielokat: [
    [50.0632, 19.9352],
    [50.0632, 19.9395],
    [50.0602, 19.9395],
    [50.0602, 19.9352],
  ],
  liczbaHulajnog: 12,
  ...over,
})

export const adminZonesFixture: AdminZone[] = [
  adminZoneFixture(),
  adminZoneFixture({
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
  }),
  adminZoneFixture({
    id: 7,
    nazwa: 'Dworzec Główny',
    typ: 'popyt',
    liczbaHulajnog: 0,
    wielokat: [
      [50.0655, 19.9425],
      [50.0655, 19.9475],
      [50.0625, 19.9475],
      [50.0625, 19.9425],
    ],
  }),
]

/** Happy path for the zone endpoints. */
export const adminZonesHandlers = [
  http.get('/api/admin/zones', () => HttpResponse.json(adminZonesFixture)),
  http.post('/api/admin/zones', async ({ request }) =>
    HttpResponse.json(
      {
        id: 99,
        liczbaHulajnog: 0,
        ...((await request.json()) as Omit<AdminZone, 'id' | 'liczbaHulajnog'>),
      },
      { status: 201 },
    ),
  ),
  http.put('/api/admin/zones/:id', async ({ request, params }) =>
    HttpResponse.json({
      id: Number(params.id),
      liczbaHulajnog: 0,
      ...((await request.json()) as Omit<AdminZone, 'id' | 'liczbaHulajnog'>),
    }),
  ),
  http.delete('/api/admin/zones/:id', () => new HttpResponse(null, { status: 204 })),
]
