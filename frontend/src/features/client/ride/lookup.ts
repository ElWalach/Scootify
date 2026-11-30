import { apiFetch } from '../../../api/client'
import type { Page, Scooter } from '../../../api/types'
import { findScooterByCode } from './utils'

/** The API matches `q` as a prefix and accepts at most 50 characters. */
export const CODE_MAX_LENGTH = 50

/**
 * Resolves a typed scooter code (e.g. `SC-0427`) to a scooter via `GET /api/scooters?q=`, then matches it exactly
 * (case-insensitive). Throws an `Error` with a Polish message for an empty, too long or unknown code.
 */
export async function lookupScooterByCode(rawCode: string): Promise<Scooter> {
  const code = rawCode.trim()
  if (code === '') throw new Error('Podaj kod hulajnogi.')
  if (code.length > CODE_MAX_LENGTH) {
    throw new Error(`Kod może mieć najwyżej ${CODE_MAX_LENGTH} znaków.`)
  }
  const page = await apiFetch<Page<Scooter>>('/scooters', { query: { q: code, liczba: 100 } })
  const scooter = findScooterByCode(page.elementy, code)
  if (!scooter) throw new Error('Nie znaleziono hulajnogi o tym kodzie. Sprawdź kod na kierownicy.')
  return scooter
}
