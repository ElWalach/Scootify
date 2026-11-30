// Shared API types mirroring docs/api.md. Extend per feature.
export type { Priority, ReportStatus, ScooterStatus } from '../components/ui'

export type Rola = 'klient' | 'serwisant' | 'administrator'

// ── Auth (docs/api.md: "Auth") ──
/** `User` returned by login/register/me. Stage-1 accounts have `null` profile fields. */
export type User = {
  id: number
  login: string
  imieNazwisko: string | null
  email: string | null
  telefon: string | null
  rola: Rola
  saldo: number
  zablokowany: boolean
  utworzono: string | null
}

export type LoginRequest = { login: string; haslo: string; zapamietaj: boolean }

export type RegisterRequest = {
  imieNazwisko: string
  email: string
  telefon: string
  haslo: string
  haslo2: string
  akceptacjaRegulaminu: boolean
  zgodaMarketing: boolean
}

/** Paged list response: `{ elementy, strona, liczba, razem }`. */
export type Page<T> = {
  elementy: T[]
  strona: number
  liczba: number
  razem: number
}

/** Error envelope body: `{ blad: { kod, komunikat, pola } }`. */
export type ApiErrorBody = {
  blad: { kod: string; komunikat: string; pola?: Record<string, string> }
}

// ── Catalog & public content (docs/api.md: "Scooter catalog", "Public content") ──
export type { LatLng, Scooter, Zone, ZoneType } from '../components/map/types'

/** `GET /api/scooters/{id}` adds these fields to `Scooter`. */
export type ScooterDetail = import('../components/map/types').Scooter & {
  numerSeryjny: string | null
  dataZakupu: string | null
  online: boolean
}

/** Query params of `GET /api/scooters` (all optional, combinable). */
export type ScooterQuery = {
  status?: import('../components/ui').ScooterStatus[]
  bateriaOd?: number
  bateriaDo?: number
  strefa?: number
  model?: number
  q?: string
  lat?: number
  lng?: number
  promien?: number
  minLat?: number
  maxLat?: number
  minLng?: number
  maxLng?: number
  sort?: 'id' | 'bateria' | '-bateria' | 'kodQr' | 'odleglosc'
  strona?: number
  liczba?: number
}

export type PricingType = 'minutowy' | 'pakiet' | 'abonament'

export type Pricing = {
  id: number
  nazwa: string
  typ: PricingType
  cena: number
  oplataOdblokowanie: number
  minuty: number | null
  waznoscDni: number | null
  opis: string | null
  cechy: string[]
  wyrozniony: boolean
}

export type Stats = { pojazdy: number; dostepne: number; ocena: number }

export type ContactRequest = { imie: string; email: string; wiadomosc: string }

// ── My account (docs/api.md: "My account – /api/me/*") ──
export type ActivePackage = {
  nazwa: string
  /** `null` for unlimited subscriptions. */
  pozostaleMinuty: number | null
  /** ISO time; `null` when the package never expires. */
  waznyDo: string | null
}

export type Wallet = {
  saldo: number
  aktywnyPakiet: ActivePackage | null
  metodaPlatnosci: { typ: string; ostatnie4: string }
}

export type TransactionType = 'doladowanie' | 'przejazd' | 'pakiet' | 'kara'

/** `kwota` is positive for money in, negative for money out. */
export type Transaction = {
  id: number
  typ: TransactionType
  kwota: number
  opis: string | null
  utworzono: string
}

export type BuyPackageResponse = { saldo: number; aktywnyPakiet: ActivePackage }
