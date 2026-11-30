import { http, HttpResponse } from 'msw'
import type { Rola, User } from '../../api/types'

/** `User` per role (docs/api.md "Auth"). Override fields with `over`. */
export const userFixture = (rola: Rola = 'klient', over: Partial<User> = {}): User => ({
  id: { klient: 7, serwisant: 8, administrator: 1 }[rola],
  login: `${rola}@scootify.pl`,
  imieNazwisko: { klient: 'Jan Kowalski', serwisant: 'Adam Serwis', administrator: 'Anna Admin' }[
    rola
  ],
  email: `${rola}@scootify.pl`,
  telefon: '+48 123 456 789',
  rola,
  saldo: rola === 'klient' ? 25 : 0,
  zablokowany: false,
  utworzono: '2026-03-01T12:00:00',
  ...over,
})

export const apiError = (status: number, kod: string, komunikat: string, pola = {}) =>
  HttpResponse.json({ blad: { kod, komunikat, pola } }, { status })

/** Anonymous by default: `GET /api/auth/me` → 401. Tests log in with `server.use(...loggedInAs(rola))`. */
export const authHandlers = [
  http.get('/api/auth/me', () => apiError(401, 'NIEZALOGOWANY', 'Zaloguj się, aby kontynuować.')),
  http.post('/api/auth/logout', () => new HttpResponse(null, { status: 204 })),
]

/** `me` returns the given user (for guard / layout tests). */
export const loggedInAs = (rola: Rola | User) => {
  const user = typeof rola === 'string' ? userFixture(rola) : rola
  return [http.get('/api/auth/me', () => HttpResponse.json(user))]
}
