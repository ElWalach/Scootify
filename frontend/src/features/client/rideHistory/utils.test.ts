import { describe, expect, it } from 'vitest'
import { rideHistoryFixture } from '../../../test/fixtures/rideHistory'
import {
  dayLabel,
  formatAmount,
  formatMinutes,
  formatRoute,
  groupRidesByDay,
  parsePeriod,
} from './utils'

describe('parsePeriod', () => {
  it.each(['ten_miesiac', 'poprzedni_miesiac', 'wszystkie'] as const)('accepts %s', (okres) => {
    expect(parsePeriod(okres)).toBe(okres)
  })

  it.each([null, '', 'ten-miesiac', 'Wszystkie'])('falls back to the default for %s', (raw) => {
    expect(parsePeriod(raw)).toBe('ten_miesiac')
  })
})

describe('formatting', () => {
  it('formats amounts without the ",00" cents', () => {
    // formatPLN separates the number from "zł" with a no-break space (U+00A0), so match any whitespace.
    expect(formatAmount(142)).toMatch(/^142\szł$/)
    expect(formatAmount(11.25)).toMatch(/^11,25\szł$/)
  })

  it('rounds the duration to whole minutes, at least 1 for a real ride', () => {
    expect(formatMinutes(540)).toBe('9 min')
    expect(formatMinutes(30)).toBe('1 min')
    expect(formatMinutes(0)).toBe('0 min')
  })

  it('shows a dash when the ride has no end time (czasSek null)', () => {
    expect(formatMinutes(null)).toBe('–')
  })

  it('joins the route and drops a missing end', () => {
    expect(formatRoute('Kazimierz', 'Rynek Główny')).toBe('Kazimierz → Rynek Główny')
    expect(formatRoute('Kazimierz', null)).toBe('Kazimierz')
    expect(formatRoute(null, null)).toBe('Trasa nieznana')
  })
})

describe('dayLabel', () => {
  const now = new Date(2026, 10, 30, 12, 0)

  it('uses "Dziś" and "Wczoraj" for the two last days', () => {
    expect(dayLabel('2026-11-30T08:12:00', now)).toBe('Dziś')
    expect(dayLabel('2026-11-29T17:40:00', now)).toBe('Wczoraj')
  })

  it('uses the short day and month, with the year only for another year', () => {
    expect(dayLabel('2026-11-12T09:05:00', now)).toMatch(/^12 lis$/)
    expect(dayLabel('2025-11-12T09:05:00', now)).toContain('2025')
  })
})

describe('groupRidesByDay', () => {
  it('keeps the API order and groups rides of the same local day', () => {
    const now = new Date(2026, 10, 30, 12, 0)
    const rides = [
      rideHistoryFixture({ id: 1, rozpoczecie: '2026-11-30T08:12:00' }),
      rideHistoryFixture({ id: 2, rozpoczecie: '2026-11-30T07:00:00' }),
      rideHistoryFixture({ id: 3, rozpoczecie: '2026-11-12T09:05:00' }),
    ]

    const groups = groupRidesByDay(rides, now)

    expect(groups.map((g) => g.label)).toEqual(['Dziś', expect.stringMatching(/^12 lis$/)])
    expect(groups[0].rides.map((r) => r.id)).toEqual([1, 2])
    expect(groups[1].rides.map((r) => r.id)).toEqual([3])
  })

  it('returns no groups for no rides', () => {
    expect(groupRidesByDay([])).toEqual([])
  })
})
