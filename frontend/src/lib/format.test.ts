import { describe, expect, it } from 'vitest'
import { formatDateTime, formatDuration, formatKm, formatPercent, formatPLN } from './format'

// Intl pl-PL uses U+00A0 (no-break space) as the thousands separator and before units.
// Expected strings spell it out explicitly so the tests pin the real output.
const NBSP = ' '

describe('formatPLN', () => {
  it('formats with a decimal comma and the złoty symbol', () => {
    expect(formatPLN(10.4)).toBe(`10,40${NBSP}zł`)
  })

  it('always shows two fraction digits', () => {
    expect(formatPLN(5)).toBe(`5,00${NBSP}zł`)
    expect(formatPLN(0)).toBe(`0,00${NBSP}zł`)
  })

  it('rounds to two decimal places (half away from zero)', () => {
    expect(formatPLN(10.456)).toBe(`10,46${NBSP}zł`)
    expect(formatPLN(10.994)).toBe(`10,99${NBSP}zł`)
  })

  it('groups thousands with a no-break space, including 4-digit numbers', () => {
    expect(formatPLN(1200)).toBe(`1${NBSP}200,00${NBSP}zł`)
    expect(formatPLN(12000.4)).toBe(`12${NBSP}000,40${NBSP}zł`)
    expect(formatPLN(1234567.89)).toBe(`1${NBSP}234${NBSP}567,89${NBSP}zł`)
  })

  it('keeps the minus sign for negative amounts', () => {
    expect(formatPLN(-5)).toBe(`-5,00${NBSP}zł`)
  })

  it('throws a RangeError for NaN and infinite values', () => {
    expect(() => formatPLN(Number.NaN)).toThrow(RangeError)
    expect(() => formatPLN(Number.POSITIVE_INFINITY)).toThrow(RangeError)
  })
})

describe('formatKm', () => {
  it('formats with one decimal place and a km unit', () => {
    expect(formatKm(2.4)).toBe(`2,4${NBSP}km`)
  })

  it('drops the decimal part for whole numbers', () => {
    expect(formatKm(2)).toBe(`2${NBSP}km`)
    expect(formatKm(0)).toBe(`0${NBSP}km`)
  })

  it('rounds to one decimal place', () => {
    expect(formatKm(2.46)).toBe(`2,5${NBSP}km`)
    expect(formatKm(2.44)).toBe(`2,4${NBSP}km`)
  })

  it('groups thousands with a no-break space', () => {
    expect(formatKm(1234.5)).toBe(`1${NBSP}234,5${NBSP}km`)
  })

  it('throws a RangeError for negative, NaN and infinite distances', () => {
    expect(() => formatKm(-1)).toThrow(RangeError)
    expect(() => formatKm(Number.NaN)).toThrow(RangeError)
    expect(() => formatKm(Number.POSITIVE_INFINITY)).toThrow(RangeError)
  })
})

describe('formatPercent', () => {
  it('appends a percent sign without a space (pl-PL style)', () => {
    expect(formatPercent(74)).toBe('74%')
  })

  it('uses a decimal comma and keeps one fraction digit', () => {
    expect(formatPercent(12.5)).toBe('12,5%')
  })

  it('rounds to one decimal place', () => {
    expect(formatPercent(12.36)).toBe('12,4%')
  })

  it('handles the boundaries 0 and 100', () => {
    expect(formatPercent(0)).toBe('0%')
    expect(formatPercent(100)).toBe('100%')
  })

  it('throws a RangeError for NaN and infinite values', () => {
    expect(() => formatPercent(Number.NaN)).toThrow(RangeError)
    expect(() => formatPercent(Number.NEGATIVE_INFINITY)).toThrow(RangeError)
  })
})

describe('formatDuration', () => {
  it('formats minutes and seconds as m:ss with zero-padded seconds', () => {
    expect(formatDuration(754)).toBe('12:34')
    expect(formatDuration(59)).toBe('00:59')
  })

  it('pads minutes to two digits below one hour', () => {
    expect(formatDuration(0)).toBe('00:00')
    expect(formatDuration(5 * 60 + 7)).toBe('05:07')
  })

  it('switches to h:mm:ss at one hour and above', () => {
    expect(formatDuration(3600)).toBe('1:00:00')
    expect(formatDuration(3723)).toBe('1:02:03')
    expect(formatDuration(36000 + 59 * 60 + 59)).toBe('10:59:59')
  })

  it('truncates fractional seconds', () => {
    expect(formatDuration(45.9)).toBe('00:45')
  })

  it('throws a RangeError for negative, NaN and infinite durations', () => {
    expect(() => formatDuration(-1)).toThrow(RangeError)
    expect(() => formatDuration(Number.NaN)).toThrow(RangeError)
    expect(() => formatDuration(Number.POSITIVE_INFINITY)).toThrow(RangeError)
  })
})

describe('formatDateTime', () => {
  it('formats a Date as dd.MM.yyyy, HH:mm', () => {
    expect(formatDateTime(new Date(2026, 10, 30, 15, 6))).toBe('30.11.2026, 15:06')
  })

  it('zero-pads day, month and hour', () => {
    expect(formatDateTime(new Date(2026, 0, 5, 9, 3))).toBe('05.01.2026, 09:03')
  })

  it('accepts the backend local ISO format and shows the same clock time', () => {
    expect(formatDateTime('2026-11-30T15:06:00')).toBe('30.11.2026, 15:06')
    expect(formatDateTime('2026-01-05T09:03:00')).toBe('05.01.2026, 09:03')
  })

  it('throws a RangeError for an unparsable value', () => {
    expect(() => formatDateTime('not-a-date')).toThrow(RangeError)
    expect(() => formatDateTime(new Date(Number.NaN))).toThrow(RangeError)
  })
})
