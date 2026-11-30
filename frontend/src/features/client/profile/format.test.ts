import { describe, expect, it } from 'vitest'
import { initialsOf, memberSince } from './format'

describe('memberSince', () => {
  it('uses the genitive month name and year', () => {
    expect(memberSince('2026-03-01T12:00:00')).toBe('Klient od marca 2026')
    expect(memberSince('2025-09-30T23:59:00')).toBe('Klient od września 2025')
  })

  it('returns null for unknown or malformed dates', () => {
    expect(memberSince(null)).toBeNull()
    expect(memberSince('2026-13-01T00:00:00')).toBeNull()
    expect(memberSince('nie data')).toBeNull()
  })
})

describe('initialsOf', () => {
  it('takes the first and last word of the name', () => {
    expect(initialsOf('Jan Kowalski', 'x')).toBe('JK')
    expect(initialsOf('Anna Maria Nowak', 'x')).toBe('AN')
  })

  it('uses the single word or the login when the name is missing', () => {
    expect(initialsOf('Anna', 'x')).toBe('A')
    expect(initialsOf(null, 'klient@scootify.pl')).toBe('K')
  })
})
