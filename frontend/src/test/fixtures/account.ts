import { http, HttpResponse } from 'msw'
import type { Transaction, Wallet } from '../../api/types'
import { pageOf } from './catalog'

/** Fixtures for `/api/me/*` (docs/api.md "My account"). Sections: wallet. */

// ── Wallet ──
export const walletFixture = (over: Partial<Wallet> = {}): Wallet => ({
  saldo: 48.2,
  aktywnyPakiet: { nazwa: 'Pakiet 60 min', pozostaleMinuty: 34, waznyDo: '2026-12-20T10:00:00' },
  metodaPlatnosci: { typ: 'karta', ostatnie4: '4242' },
  ...over,
})

export const transactionFixture = (over: Partial<Transaction> = {}): Transaction => ({
  id: 1,
  typ: 'przejazd',
  kwota: -11.25,
  opis: 'Przejazd SC-0427',
  utworzono: '2026-11-30T08:26:00',
  ...over,
})

export const transactionsFixture: Transaction[] = [
  transactionFixture(),
  transactionFixture({
    id: 2,
    typ: 'doladowanie',
    kwota: 50,
    opis: 'Doładowanie',
    utworzono: '2026-11-29T18:00:00',
  }),
  transactionFixture({
    id: 3,
    typ: 'pakiet',
    kwota: -29.99,
    opis: 'Pakiet 60 min',
    utworzono: '2026-11-08T18:30:00',
  }),
]

/** Static happy-path handlers; tests needing state (balance after top-up) override with `server.use`. */
export const accountHandlers = [
  http.get('/api/me/wallet', () => HttpResponse.json(walletFixture())),
  http.get('/api/me/transactions', () => HttpResponse.json(pageOf(transactionsFixture))),
  http.post('/api/me/wallet/topup', () => HttpResponse.json({ saldo: 98.2 })),
]
