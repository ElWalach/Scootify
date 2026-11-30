// Shared API types mirroring docs/api.md. Extend per feature.
export type { Priority, ReportStatus, ScooterStatus } from '../components/ui'

export type Rola = 'klient' | 'serwisant' | 'administrator'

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
