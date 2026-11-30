/** Genitive month names: "Klient od marca 2026". */
const MONTHS_GEN = [
  'stycznia',
  'lutego',
  'marca',
  'kwietnia',
  'maja',
  'czerwca',
  'lipca',
  'sierpnia',
  'września',
  'października',
  'listopada',
  'grudnia',
]

/**
 * `"2026-03-01T12:00:00"` → `"Klient od marca 2026"`; `null` when unknown (stage-1 accounts).
 * Reads the calendar fields from the string, so no time-zone shift can move the month.
 */
export function memberSince(utworzono: string | null): string | null {
  const match = /^(\d{4})-(\d{2})/.exec(utworzono ?? '')
  const month = match ? MONTHS_GEN[Number(match[2]) - 1] : undefined
  return match && month ? `Klient od ${month} ${match[1]}` : null
}

/** Avatar initials: first letters of first and last word ("Jan Kowalski" → "JK"), else the fallback letter. */
export function initialsOf(name: string | null, fallback: string): string {
  const words = (name ?? '').trim().split(/\s+/).filter(Boolean)
  const picked = words.length >= 2 ? [words[0], words[words.length - 1]] : words
  const initials = picked
    .map((word) => word.charAt(0))
    .join('')
    .toUpperCase()
  return initials || fallback.charAt(0).toUpperCase()
}
