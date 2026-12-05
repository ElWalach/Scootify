import { describe, expect, it } from 'vitest'
import { hasFleetFilters, plural, readFleetFilters, writeFleetFilters } from './query'

describe('fleet URL filters', () => {
  it('reads every filter from the URL', () => {
    const params = new URLSearchParams(
      'q=SC-03&status=w_serwisie&model=2&strefa=1&sort=-bateria&strona=3',
    )
    expect(readFleetFilters(params)).toEqual({
      q: 'SC-03',
      status: 'w_serwisie',
      model: 2,
      strefa: 1,
      sort: '-bateria',
      strona: 3,
    })
  })

  it('falls back to defaults for unknown or malformed values', () => {
    const filters = readFleetFilters(
      new URLSearchParams('status=zepsuta&model=abc&strefa=-1&sort=model&strona=0'),
    )
    expect(filters).toEqual({
      q: '',
      status: undefined,
      model: undefined,
      strefa: undefined,
      sort: 'id',
      strona: 1,
    })
  })

  it('caps the search text at 50 characters', () => {
    expect(readFleetFilters(new URLSearchParams(`q=${'a'.repeat(80)}`)).q).toHaveLength(50)
  })

  it('writes only non-default values, so the default view has a clean URL', () => {
    expect(writeFleetFilters(readFleetFilters(new URLSearchParams()))).toHaveProperty('size', 0)
    const params = writeFleetFilters({
      q: 'SC',
      status: 'dostepna',
      sort: 'kodQr',
      strona: 2,
      model: 1,
    })
    expect(params.toString()).toBe('q=SC&status=dostepna&model=1&sort=kodQr&strona=2')
  })

  it('round-trips through the URL', () => {
    const filters = {
      q: 'XM',
      status: 'do_naladowania' as const,
      strefa: 4,
      sort: 'bateria' as const,
      strona: 2,
      model: undefined,
    }
    expect(readFleetFilters(writeFleetFilters(filters))).toEqual({ ...filters, sort: 'bateria' })
  })

  it('reports whether any search or filter is active (sort and page do not count)', () => {
    expect(hasFleetFilters(readFleetFilters(new URLSearchParams('sort=kodQr&strona=2')))).toBe(
      false,
    )
    expect(hasFleetFilters(readFleetFilters(new URLSearchParams('q=a')))).toBe(true)
  })
})

describe('plural', () => {
  const forms: [string, string, string] = ['pojazd', 'pojazdy', 'pojazdów']
  it.each([
    [1, 'pojazd'],
    [2, 'pojazdy'],
    [4, 'pojazdy'],
    [5, 'pojazdów'],
    [12, 'pojazdów'],
    [22, 'pojazdy'],
    [1186, 'pojazdów'],
  ])('%i → %s', (n, expected) => {
    expect(plural(n, forms)).toBe(expected)
  })
})
