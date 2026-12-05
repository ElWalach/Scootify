import { describe, expect, it } from 'vitest'
import {
  isIsoDate,
  isRangeInverted,
  nextSort,
  parseRentalFilters,
  toRentalSearchParams,
} from './filters'

describe('parseRentalFilters', () => {
  it('returns no filters and page 1 for an empty URL', () => {
    expect(parseRentalFilters(new URLSearchParams(''))).toEqual({
      status: undefined,
      q: undefined,
      od: undefined,
      do: undefined,
      sort: undefined,
      strona: 1,
    })
  })

  it('keeps valid values', () => {
    const params = new URLSearchParams(
      'status=zakonczony&q=anna&od=2026-11-01&do=2026-11-30&sort=-koszt&strona=4',
    )
    expect(parseRentalFilters(params)).toEqual({
      status: 'zakonczony',
      q: 'anna',
      od: '2026-11-01',
      do: '2026-11-30',
      sort: '-koszt',
      strona: 4,
    })
  })

  it('drops unknown statuses and sort keys, malformed dates and bad pages', () => {
    const params = new URLSearchParams(
      'status=gotowe&sort=numer&od=2026-2-1&do=2026-02-30&strona=0',
    )
    expect(parseRentalFilters(params)).toMatchObject({
      status: undefined,
      sort: undefined,
      od: undefined,
      do: undefined,
      strona: 1,
    })
    expect(parseRentalFilters(new URLSearchParams('strona=2.5')).strona).toBe(1)
    expect(parseRentalFilters(new URLSearchParams('strona=abc')).strona).toBe(1)
  })

  it('trims the search text, treats blank text as no search and caps it at 100 characters', () => {
    expect(parseRentalFilters(new URLSearchParams('q=%20%20')).q).toBeUndefined()
    expect(parseRentalFilters(new URLSearchParams('q=%20jan%20')).q).toBe('jan')
    expect(parseRentalFilters(new URLSearchParams(`q=${'a'.repeat(150)}`)).q).toHaveLength(100)
  })
})

describe('toRentalSearchParams', () => {
  it('writes only the filters that are set and omits page 1', () => {
    const params = toRentalSearchParams({
      status: 'nieoplacony',
      q: 'SC-0427',
      od: undefined,
      do: '2026-11-30',
      sort: undefined,
      strona: 1,
    })
    expect(params.toString()).toBe('status=nieoplacony&q=SC-0427&do=2026-11-30')
  })

  it('writes the page when it is past the first', () => {
    expect(toRentalSearchParams({ strona: 3 }).toString()).toBe('strona=3')
  })

  it('round-trips through parseRentalFilters', () => {
    const filters = {
      status: 'anulowany' as const,
      q: 'Kowalski',
      od: '2026-01-01',
      do: '2026-01-31',
      sort: 'rozpoczecie' as const,
      strona: 2,
    }
    expect(parseRentalFilters(toRentalSearchParams(filters))).toEqual(filters)
  })
})

describe('isIsoDate', () => {
  it('accepts real calendar dates only', () => {
    expect(isIsoDate('2028-02-29')).toBe(true)
    expect(isIsoDate('2026-02-29')).toBe(false)
    expect(isIsoDate('2026-13-01')).toBe(false)
    expect(isIsoDate('16.11.2026')).toBe(false)
  })
})

describe('isRangeInverted', () => {
  it('is true only when both ends are set and the start is after the end', () => {
    expect(isRangeInverted({ strona: 1, od: '2026-02-02', do: '2026-02-01' })).toBe(true)
    expect(isRangeInverted({ strona: 1, od: '2026-02-01', do: '2026-02-01' })).toBe(false)
    expect(isRangeInverted({ strona: 1, od: '2026-02-02' })).toBe(false)
    expect(isRangeInverted({ strona: 1, do: '2026-02-01' })).toBe(false)
  })
})

describe('nextSort', () => {
  it('sorts descending first, then flips to ascending', () => {
    expect(nextSort('-rozpoczecie', 'koszt')).toBe('-koszt')
    expect(nextSort('-koszt', 'koszt')).toBe('koszt')
    expect(nextSort('koszt', 'koszt')).toBe('-koszt')
    expect(nextSort('koszt', 'czas')).toBe('-czas')
  })
})
