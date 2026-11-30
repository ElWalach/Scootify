import { formatPLN } from '../../../lib/format'

export const MIN_TOPUP = 5
export const MAX_TOPUP = 500

/** "99,00 zł" → "99 zł" (as in the design's "Doładuj 50 zł"), "12,50 zł" stays. */
export const formatPrice = (amount: number) => formatPLN(amount).replace(/,00(?=\s)/, '')

/**
 * `?next=` is honoured only for same-origin paths inside the client app (`/app`, `/app/...`); anything else
 * (other areas, absolute / protocol-relative URLs, backslashes) is dropped so it can't become an open redirect.
 */
export function safeNext(next: string | null): string | null {
  if (!next || next.startsWith('//') || next.includes('\\')) return null
  const path = next.split(/[?#]/)[0]
  return path === '/app' || path.startsWith('/app/') ? next : null
}

/** Validates the custom top-up amount typed by the user; returns the amount or a Polish error message. */
export function parseTopUpAmount(raw: string): { amount: number } | { error: string } {
  const text = raw.trim().replace(',', '.')
  if (text === '') return { error: 'Podaj kwotę doładowania.' }
  if (!/^\d+(\.\d+)?$/.test(text)) return { error: 'Wpisz poprawną kwotę, np. 25 lub 12,50.' }
  if (!/^\d+(\.\d{1,2})?$/.test(text)) return { error: 'Użyj maksymalnie 2 miejsc po przecinku.' }
  const amount = Number(text)
  if (amount < MIN_TOPUP || amount > MAX_TOPUP) {
    return { error: `Kwota musi mieścić się w przedziale ${MIN_TOPUP}–${MAX_TOPUP} zł.` }
  }
  return { amount }
}

/** "+50,00 zł" / "−11,25 zł" (real minus sign, as in the design). */
export function formatSigned(amount: number): string {
  return `${amount > 0 ? '+' : amount < 0 ? '−' : ''}${formatPLN(Math.abs(amount))}`
}

const timeFormatter = new Intl.DateTimeFormat('pl-PL', { hour: '2-digit', minute: '2-digit' })
const dayFormatter = new Intl.DateTimeFormat('pl-PL', { day: 'numeric', month: 'short' })
const dayStart = (d: Date) => new Date(d.getFullYear(), d.getMonth(), d.getDate()).getTime()

/** "Dziś, 08:26" · "Wczoraj" · "8 lis" (ISO strings without offset are local time, like the backend's). */
export function formatTransactionDate(iso: string, now: Date = new Date()): string {
  const date = new Date(iso)
  const days = Math.round((dayStart(now) - dayStart(date)) / 86_400_000)
  if (days === 0) return `Dziś, ${timeFormatter.format(date)}`
  if (days === 1) return 'Wczoraj'
  return dayFormatter.format(date)
}
