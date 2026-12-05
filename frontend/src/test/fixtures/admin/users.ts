import { http, HttpResponse } from 'msw'
import type {
  AdminUser,
  AdminUserCreate,
  AdminUserDetail,
  AdminUserPatch,
} from '../../../api/admin/users'
import { apiError } from '../auth'

/** Fixtures for `/api/admin/users` (docs/api.md "Admin – users"). Admin id 1 is the logged-in admin (`userFixture('administrator')`). */

export const adminUserFixture = (over: Partial<AdminUser> = {}): AdminUser => ({
  id: 9,
  login: 'jan.kowalski@mail.pl',
  imieNazwisko: 'Jan Kowalski',
  email: 'jan.kowalski@mail.pl',
  telefon: '+48 500 100 200',
  rola: 'klient',
  saldo: 48.2,
  zablokowany: false,
  utworzono: '2026-03-01T10:00:00',
  liczbaPrzejazdow: 23,
  ostatniPrzejazd: '2026-11-30T08:26:00',
  ...over,
})

/** Mixed roles and statuses, ordered by id. Row 1 is the logged-in administrator (own row). */
export const adminUsersFixture: AdminUser[] = [
  adminUserFixture({
    id: 1,
    login: 'admin@scootify.pl',
    imieNazwisko: 'Anna Admin',
    email: 'admin@scootify.pl',
    telefon: '+48 500 000 001',
    rola: 'administrator',
    saldo: 0,
    liczbaPrzejazdow: 0,
    ostatniPrzejazd: null,
  }),
  adminUserFixture(),
  adminUserFixture({
    id: 3,
    login: 't.wojcik@scootify.pl',
    imieNazwisko: 'Tomasz Wójcik',
    email: 't.wojcik@scootify.pl',
    telefon: '+48 500 000 003',
    rola: 'serwisant',
    saldo: 0,
    liczbaPrzejazdow: 0,
    ostatniPrzejazd: null,
  }),
  adminUserFixture({
    id: 4,
    login: 'maria.l@mail.pl',
    imieNazwisko: 'Maria Lewandowska',
    email: 'maria.l@mail.pl',
    telefon: '+48 500 000 004',
    saldo: 12,
    liczbaPrzejazdow: 61,
  }),
  adminUserFixture({
    id: 5,
    login: 'k.dabrowski@mail.pl',
    imieNazwisko: 'Krzysztof Dąbrowski',
    email: 'k.dabrowski@mail.pl',
    telefon: '+48 500 000 005',
    zablokowany: true,
    saldo: -21.28,
    liczbaPrzejazdow: 4,
  }),
  adminUserFixture({
    id: 6,
    login: 'e.mazur@scootify.pl',
    imieNazwisko: 'Ewa Mazur',
    email: 'e.mazur@scootify.pl',
    telefon: '+48 500 000 006',
    rola: 'serwisant',
    saldo: 0,
    liczbaPrzejazdow: 0,
    ostatniPrzejazd: null,
  }),
]

export const adminUserDetailFixture = (over: Partial<AdminUserDetail> = {}): AdminUserDetail => ({
  ...adminUserFixture(),
  przejazdy: [
    {
      id: 71,
      rozpoczecie: '2026-11-30T08:00:00',
      zakonczenie: '2026-11-30T08:26:00',
      status: 'zakonczony',
      koszt: 11.25,
      hulajnoga: { id: 1, kodQr: 'SC-0427' },
    },
    {
      id: 70,
      rozpoczecie: '2026-11-28T17:10:00',
      zakonczenie: '2026-11-28T17:40:00',
      status: 'nieoplacony',
      koszt: 8.3,
      hulajnoga: { id: 3, kodQr: 'SC-0158' },
    },
  ],
  transakcje: { liczba: 5, suma: 36.9, ostatnia: '2026-11-30T08:26:00' },
  ...over,
})

/** Substring match on name, login, e-mail or phone, case-insensitive (as the backend does). */
const matchesQ = (user: AdminUser, q: string) =>
  [user.imieNazwisko, user.login, user.email, user.telefon].some((field) =>
    (field ?? '').toLocaleLowerCase('pl-PL').includes(q.toLocaleLowerCase('pl-PL')),
  )

/**
 * Stateful happy-path handlers for the admin user endpoints: filters, paging, block/role/create/delete change the
 * in-memory list like the real backend (own-account and history rules included). `server.use(...)` the result and
 * override single endpoints to simulate errors.
 */
export function adminUsersHandlers(initial: AdminUser[] = adminUsersFixture) {
  let users = [...initial]
  let nextId = 100
  const writes: { method: string; id?: number; body?: unknown }[] = []

  const handlers = [
    http.get('/api/admin/users', ({ request }) => {
      const params = new URL(request.url).searchParams
      const q = params.get('q')?.trim()
      const rola = params.get('rola')
      const zablokowany = params.get('zablokowany')
      const strona = Number(params.get('strona') ?? 1)
      const liczba = Number(params.get('liczba') ?? 20)
      const filtered = users.filter(
        (u) =>
          (!q || matchesQ(u, q)) &&
          (!rola || u.rola === rola) &&
          (!zablokowany || String(u.zablokowany) === zablokowany),
      )
      const from = (strona - 1) * liczba
      return HttpResponse.json({
        elementy: filtered.slice(from, from + liczba),
        strona,
        liczba,
        razem: filtered.length,
      })
    }),

    http.get('/api/admin/users/:id', ({ params }) => {
      const user = users.find((u) => u.id === Number(params.id))
      if (!user) return apiError(404, 'NIE_ZNALEZIONO', 'Nie znaleziono użytkownika.')
      return HttpResponse.json(adminUserDetailFixture({ ...user }))
    }),

    http.patch('/api/admin/users/:id', async ({ params, request }) => {
      const id = Number(params.id)
      const body = (await request.json()) as AdminUserPatch
      writes.push({ method: 'PATCH', id, body })
      const user = users.find((u) => u.id === id)
      if (!user) return apiError(404, 'NIE_ZNALEZIONO', 'Nie znaleziono użytkownika.')
      const updated = { ...user, ...body }
      users = users.map((u) => (u.id === id ? updated : u))
      return HttpResponse.json(updated)
    }),

    http.post('/api/admin/users', async ({ request }) => {
      const body = (await request.json()) as AdminUserCreate
      writes.push({ method: 'POST', body })
      const created = adminUserFixture({
        id: nextId++,
        login: body.email.toLowerCase(),
        imieNazwisko: body.imieNazwisko,
        email: body.email.toLowerCase(),
        telefon: body.telefon,
        rola: body.rola,
        saldo: 0,
        liczbaPrzejazdow: 0,
        ostatniPrzejazd: null,
      })
      users = [...users, created]
      return HttpResponse.json(created, { status: 201 })
    }),

    http.delete('/api/admin/users/:id', ({ params }) => {
      const id = Number(params.id)
      writes.push({ method: 'DELETE', id })
      users = users.filter((u) => u.id !== id)
      return new HttpResponse(null, { status: 204 })
    }),
  ]

  return { handlers, writes }
}
