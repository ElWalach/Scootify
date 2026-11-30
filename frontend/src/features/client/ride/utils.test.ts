import { afterEach, describe, expect, it, vi } from 'vitest'
import { scootersFixture } from '../../../test/fixtures/catalog'
import {
  elapsedSeconds,
  findScooterByCode,
  prefersReducedMotion,
  settlementRows,
  summaryPath,
  topUpPathFor,
} from './utils'

describe('elapsedSeconds', () => {
  it('adds the time passed since the last answer to czasSek', () => {
    expect(elapsedSeconds(125, 1_000_000, 1_000_000)).toBe(125)
    expect(elapsedSeconds(125, 1_000_000, 1_002_900)).toBe(127)
  })

  it('never goes below czasSek when the clock is behind the answer', () => {
    expect(elapsedSeconds(60, 5_000, 1_000)).toBe(60)
  })
})

describe('findScooterByCode', () => {
  it('matches the code exactly, ignoring case and surrounding spaces', () => {
    expect(findScooterByCode(scootersFixture, ' sc-0427 ')?.id).toBe(1)
    expect(findScooterByCode(scootersFixture, 'SC-0311')?.id).toBe(2)
  })

  it('does not accept a prefix of a code', () => {
    expect(findScooterByCode(scootersFixture, 'SC-04')).toBeUndefined()
  })
})

describe('settlementRows', () => {
  const base = {
    odblokowanie: 3,
    minuty: 8,
    stawka: 0.5,
    zPakietu: 0,
    rabat: 0,
    oplataDodatkowa: 0,
    razem: 7,
  }

  it('shows the unlock fee and the ride, and leaves out zero lines', () => {
    const rows = settlementRows(base)
    expect(rows.map((r) => r.key)).toEqual(['odblokowanie', 'jazda'])
    expect(rows[0].value).toMatch(/^3,00\szł$/)
    expect(rows[1].value).toMatch(/^4,00\szł$/)
    expect(rows[1].hint).toBe('8 min')
  })

  it('highlights the out-of-zone fee', () => {
    const rows = settlementRows({ ...base, oplataDodatkowa: 20, razem: 27 })
    const penalty = rows.find((r) => r.key === 'strefa')
    expect(penalty?.tone).toBe('warning')
    expect(penalty?.value).toMatch(/^20,00\szł$/)
  })

  it('subtracts package minutes and shows the discount', () => {
    const rows = settlementRows({ ...base, zPakietu: 5, rabat: 0.5 })
    expect(rows.find((r) => r.key === 'jazda')?.value).toMatch(/^1,50\szł$/)
    expect(rows.find((r) => r.key === 'jazda')?.hint).toBe(
      '3 z 8 min płatnych, reszta z pakietu lub abonamentu',
    )
    expect(rows.find((r) => r.key === 'rabat')?.value).toMatch(/^−0,50\szł$/)
  })
})

describe('paths', () => {
  it('builds the summary and top-up paths', () => {
    expect(summaryPath(7)).toBe('/app/przejazd/7/podsumowanie')
    expect(topUpPathFor(12)).toBe('/app/portfel?next=/app/odblokuj/12')
  })
})

describe('prefersReducedMotion', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('is false when matchMedia is missing (jsdom)', () => {
    expect(prefersReducedMotion()).toBe(false)
  })

  it('reads the reduced-motion media query', () => {
    vi.stubGlobal('matchMedia', (query: string) => ({
      matches: query === '(prefers-reduced-motion: reduce)',
    }))
    expect(prefersReducedMotion()).toBe(true)
  })
})
