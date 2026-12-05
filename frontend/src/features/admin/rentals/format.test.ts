import { describe, expect, it } from 'vitest'
import { initials, rentalDuration, zamowienia } from './format'

describe('zamowienia (Polish plural)', () => {
  it('uses the singular only for exactly one', () => {
    expect(zamowienia(1)).toBe('zamówienie')
    expect(zamowienia(21)).toBe('zamówień')
  })

  it('uses the paucal form for 2–4 except 12–14', () => {
    expect(zamowienia(2)).toBe('zamówienia')
    expect(zamowienia(4)).toBe('zamówienia')
    expect(zamowienia(22)).toBe('zamówienia')
    expect(zamowienia(12)).toBe('zamówień')
    expect(zamowienia(14)).toBe('zamówień')
  })

  it('uses the genitive plural for 0, 5+ and teens', () => {
    expect(zamowienia(0)).toBe('zamówień')
    expect(zamowienia(5)).toBe('zamówień')
    expect(zamowienia(25840)).toBe('zamówień')
  })
})

describe('rentalDuration', () => {
  it('shows whole minutes', () => {
    expect(rentalDuration(840)).toBe('14 min')
    expect(rentalDuration(0)).toBe('0 min')
    expect(rentalDuration(1860)).toBe('31 min')
  })
})

describe('initials', () => {
  it('takes the first letters of the first two words, in upper case', () => {
    expect(initials('Anna Wiśniewska')).toBe('AW')
    expect(initials('  jan   kowalski  ')).toBe('JK')
    expect(initials('Żaneta Ślusarczyk-Łuków')).toBe('ŻŚ')
  })

  it('falls back to the first two letters of a single word', () => {
    expect(initials('jankowal')).toBe('JA')
    expect(initials('   ')).toBe('?')
  })
})
