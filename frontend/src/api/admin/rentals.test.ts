import { describe, expect, it } from 'vitest'
import { rentalsCsvUrl } from './rentals'

describe('rentalsCsvUrl', () => {
  it('is the bare export URL without filters', () => {
    expect(rentalsCsvUrl({})).toBe('/api/admin/rentals.csv')
  })

  it('carries every filter, in a fixed order, and skips empty values', () => {
    expect(
      rentalsCsvUrl({
        status: 'aktywny',
        q: 'SC-0427',
        od: '2026-11-01',
        do: '2026-11-30',
        sort: '-koszt',
      }),
    ).toBe(
      '/api/admin/rentals.csv?status=aktywny&q=SC-0427&od=2026-11-01&do=2026-11-30&sort=-koszt',
    )
    expect(rentalsCsvUrl({ q: '', status: undefined })).toBe('/api/admin/rentals.csv')
  })

  it('leaves out paging, which the export ignores', () => {
    expect(rentalsCsvUrl({ strona: 3, liczba: 20, status: 'anulowany' })).toBe(
      '/api/admin/rentals.csv?status=anulowany',
    )
  })

  it('encodes the search text', () => {
    expect(rentalsCsvUrl({ q: 'anna&x=1' })).toBe('/api/admin/rentals.csv?q=anna%26x%3D1')
  })
})
