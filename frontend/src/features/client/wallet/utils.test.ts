import { describe, expect, it } from 'vitest'
import { formatSigned, formatTransactionDate, parseTopUpAmount, safeNext } from './utils'

describe('safeNext', () => {
  it.each(['/app', '/app/odblokuj/3', '/app/odblokuj?x=1#y'])('accepts %s', (next) => {
    expect(safeNext(next)).toBe(next)
  })

  it.each([
    null,
    '',
    '/admin/flota',
    '/application',
    '//evil.example/app',
    'https://evil.example/app',
    '/app\\..\\evil',
    'app/portfel',
  ])('rejects %s', (next) => {
    expect(safeNext(next)).toBeNull()
  })
})

describe('parseTopUpAmount', () => {
  it.each([
    ['5', 5],
    ['500', 500],
    ['12,50', 12.5],
    ['12.5', 12.5],
    [' 75 ', 75],
  ])('accepts %s', (raw, amount) => {
    expect(parseTopUpAmount(raw)).toEqual({ amount })
  })

  it.each([
    ['', 'Podaj kwotę'],
    ['abc', 'poprawną kwotę'],
    ['-10', 'poprawną kwotę'],
    ['4,99', 'przedziale 5–500'],
    ['500,01', 'przedziale 5–500'],
    ['10,123', 'maksymalnie 2 miejsc'],
  ])('rejects %s', (raw, message) => {
    expect(parseTopUpAmount(raw)).toEqual({ error: expect.stringContaining(message) })
  })
})

describe('formatSigned', () => {
  it('uses + and a real minus sign', () => {
    expect(formatSigned(50)).toMatch(/^\+50,00\szł$/)
    expect(formatSigned(-11.25)).toMatch(/^−11,25\szł$/)
  })
})

describe('formatTransactionDate', () => {
  const now = new Date(2026, 10, 30, 12, 0)
  it('says "Dziś, HH:mm" for today, "Wczoraj" for yesterday, else day + month', () => {
    expect(formatTransactionDate('2026-11-30T08:26:00', now)).toBe('Dziś, 08:26')
    expect(formatTransactionDate('2026-11-29T23:59:00', now)).toBe('Wczoraj')
    expect(formatTransactionDate('2026-11-08T18:30:00', now)).toBe('8 lis')
  })
})
