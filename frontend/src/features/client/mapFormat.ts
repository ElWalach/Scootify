import { formatKm } from '../../lib/format'

const NBSP = String.fromCharCode(160)

/** `120` → `"120 m"`, `1450` → `"1,5 km"`. */
export function formatDistance(meters: number): string {
  return meters < 1000 ? `${Math.round(meters)}${NBSP}m` : formatKm(meters / 1000)
}

/** "1 hulajnoga", "3 hulajnogi", "7 hulajnóg", "12 hulajnóg", "22 hulajnogi". */
export function scooterCount(n: number): string {
  const last = n % 10
  const teen = n % 100 >= 12 && n % 100 <= 14
  const word = n === 1 ? 'hulajnoga' : last >= 2 && last <= 4 && !teen ? 'hulajnogi' : 'hulajnóg'
  return `${n} ${word}`
}
