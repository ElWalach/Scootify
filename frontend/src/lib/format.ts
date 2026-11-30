/**
 * Polish (pl-PL) display formatters for money, distance, percentages, durations and date-times.
 *
 * Notes:
 * - Thousands are grouped with a no-break space (U+00A0) on every number, e.g. "1 200,40 zł".
 *   `useGrouping: 'always'` is needed because CLDR's pl locale otherwise skips grouping for 4-digit
 *   numbers ("1200,40 zł"), while the design kit shows "1 200".
 * - All helpers throw a RangeError for non-finite or out-of-range input instead of rendering "NaN".
 */

const LOCALE = 'pl-PL'
const NBSP = ' '

const plnFormatter = new Intl.NumberFormat(LOCALE, {
  style: 'currency',
  currency: 'PLN',
  useGrouping: 'always',
})

const decimalFormatter = new Intl.NumberFormat(LOCALE, {
  maximumFractionDigits: 1,
  useGrouping: 'always',
})

const percentFormatter = new Intl.NumberFormat(LOCALE, {
  maximumFractionDigits: 1,
})

const dateTimeFormatter = new Intl.DateTimeFormat(LOCALE, {
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
})

function assertFinite(value: number, name: string): void {
  if (!Number.isFinite(value)) {
    throw new RangeError(`${name}: expected a finite number, got ${value}`)
  }
}

function assertNonNegative(value: number, name: string): void {
  assertFinite(value, name)
  if (value < 0) {
    throw new RangeError(`${name}: expected a non-negative number, got ${value}`)
  }
}

/** `formatPLN(10.4)` → `"10,40 zł"`, `formatPLN(1200)` → `"1 200,00 zł"`. */
export function formatPLN(amount: number): string {
  assertFinite(amount, 'formatPLN')
  return plnFormatter.format(amount)
}

/** `formatKm(2.4)` → `"2,4 km"`, `formatKm(2)` → `"2 km"`. Rounds to one decimal place. */
export function formatKm(km: number): string {
  assertNonNegative(km, 'formatKm')
  return `${decimalFormatter.format(km)}${NBSP}km`
}

/** `formatPercent(74)` → `"74%"`, `formatPercent(12.5)` → `"12,5%"`. Takes a value already in 0–100. */
export function formatPercent(percent: number): string {
  assertFinite(percent, 'formatPercent')
  return `${percentFormatter.format(percent)}%`
}

/** `formatDuration(754)` → `"12:34"`, `formatDuration(3723)` → `"1:02:03"`. Fractions are truncated. */
export function formatDuration(totalSeconds: number): string {
  assertNonNegative(totalSeconds, 'formatDuration')
  const seconds = Math.floor(totalSeconds)
  const hours = Math.floor(seconds / 3600)
  const minutes = Math.floor((seconds % 3600) / 60)
  const secs = seconds % 60
  const mm = String(minutes).padStart(2, '0')
  const ss = String(secs).padStart(2, '0')
  return hours > 0 ? `${hours}:${mm}:${ss}` : `${mm}:${ss}`
}

/**
 * `formatDateTime('2026-01-05T09:03:00')` → `"05.01.2026, 09:03"`.
 *
 * Strings without a UTC offset (the backend's local `yyyy-MM-dd'T'HH:mm:ss` format) are parsed as
 * local time and shown with the same clock reading, so the displayed time matches the stored value
 * on any browser time zone.
 */
export function formatDateTime(value: Date | string): string {
  const date = value instanceof Date ? value : new Date(value)
  if (Number.isNaN(date.getTime())) {
    throw new RangeError(`formatDateTime: invalid date ${String(value)}`)
  }
  return dateTimeFormatter.format(date)
}
