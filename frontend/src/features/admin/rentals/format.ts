/** `zamowienia(1)` → "zamówienie", `zamowienia(3)` → "zamówienia", `zamowienia(25)` → "zamówień". */
export function zamowienia(count: number): string {
  if (count === 1) return 'zamówienie'
  const last = count % 10
  const lastTwo = count % 100
  if (last >= 2 && last <= 4 && (lastTwo < 12 || lastTwo > 14)) return 'zamówienia'
  return 'zamówień'
}

/** `rentalDuration(840)` → "14 min" (rounded to whole minutes, as in the design). */
export function rentalDuration(seconds: number): string {
  return `${Math.round(seconds / 60)} min`
}

/** Avatar initials: first letters of the first two words (`"Anna Wiśniewska"` → `"AW"`), or two letters of a single word. */
export function initials(name: string): string {
  const parts = name.trim().split(/\s+/).filter(Boolean)
  if (parts.length === 0) return '?'
  const letters =
    parts.length >= 2 ? [...parts[0]][0] + [...parts[1]][0] : [...parts[0]].slice(0, 2).join('')
  return letters.toLocaleUpperCase('pl-PL')
}
