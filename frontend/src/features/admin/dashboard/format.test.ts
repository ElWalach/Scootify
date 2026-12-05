import { describe, expect, it } from 'vitest'
import type { AdminScooter } from '../../../api/admin/dashboard'
import { adminScooterFixture } from '../../../test/fixtures/admin/dashboard'
import {
  formatCount,
  formatDashboardDate,
  formatRevenue,
  formatTimeAgo,
  matchesFleetFilter,
  revenueDelta,
  segmentWidths,
  shareOfFleet,
  toIsoDay,
} from './format'

describe('formatCount / formatRevenue', () => {
  it('groups thousands with a space and drops grosze on the KPI tile', () => {
    expect(formatCount(862)).toBe('862')
    expect(formatCount(1200)).toMatch(/^1\s200$/)
    expect(formatRevenue(18420)).toMatch(/^18\s420\szł$/)
    expect(formatRevenue(412.5)).toMatch(/^413\szł$/)
  })
})

describe('formatDashboardDate', () => {
  it('prints the weekday, date and city in Polish (spec header)', () => {
    // 16 Nov 2026 is a Monday.
    expect(formatDashboardDate(new Date(2026, 10, 16, 10, 0))).toBe(
      'Poniedziałek, 16 listopada 2026 · Kraków',
    )
  })
})

describe('toIsoDay', () => {
  it('uses the local calendar day, zero-padded', () => {
    expect(toIsoDay(new Date(2026, 0, 5, 23, 59))).toBe('2026-01-05')
    expect(toIsoDay(new Date(2026, 10, 16, 0, 1))).toBe('2026-11-16')
  })
})

describe('revenueDelta', () => {
  it('shows a positive change as success with a comma decimal', () => {
    expect(revenueDelta(18420, 17311)).toEqual({ text: '+6,4%', tone: 'success' })
  })

  it('shows a drop as danger', () => {
    expect(revenueDelta(900, 1000)).toEqual({ text: '-10%', tone: 'danger' })
  })

  it('is omitted when yesterday had no revenue', () => {
    expect(revenueDelta(120, 0)).toBeUndefined()
  })
})

describe('shareOfFleet', () => {
  it('rounds the share and treats an empty fleet as 0', () => {
    expect(shareOfFleet(862, 1188)).toBe(73)
    expect(shareOfFleet(184, 1188)).toBe(15)
    expect(shareOfFleet(5, 0)).toBe(0)
  })
})

describe('formatTimeAgo', () => {
  const now = new Date(2026, 10, 16, 10, 0)

  it('uses minutes, then hours, then days', () => {
    expect(formatTimeAgo('2026-11-16T09:48:00', now)).toBe('12 min temu')
    expect(formatTimeAgo('2026-11-16T09:00:00', now)).toBe('1 h temu')
    expect(formatTimeAgo('2026-11-14T10:00:00', now)).toBe('2 dni temu')
    expect(formatTimeAgo('2026-11-15T10:00:00', now)).toBe('1 dzień temu')
  })

  it('never shows a negative age for a timestamp in the future', () => {
    expect(formatTimeAgo('2026-11-16T10:05:00', now)).toBe('0 min temu')
  })
})

describe('matchesFleetFilter', () => {
  const available: AdminScooter = adminScooterFixture({ bateria: 80 })
  const lowBattery: AdminScooter = adminScooterFixture({ bateria: 19 })
  const inService: AdminScooter = adminScooterFixture({ status: 'w_serwisie', bateria: 80 })
  const openReport: AdminScooter = adminScooterFixture({ otwarteZgloszenia: 2, bateria: 80 })

  it('"all" keeps every scooter', () => {
    for (const s of [available, lowBattery, inService, openReport]) {
      expect(matchesFleetFilter(s, 'all')).toBe(true)
    }
  })

  it('"faults" keeps scooters in service or with an open report', () => {
    expect(matchesFleetFilter(available, 'faults')).toBe(false)
    expect(matchesFleetFilter(lowBattery, 'faults')).toBe(false)
    expect(matchesFleetFilter(inService, 'faults')).toBe(true)
    expect(matchesFleetFilter(openReport, 'faults')).toBe(true)
  })

  it('"lowBattery" keeps scooters below 20 %', () => {
    expect(matchesFleetFilter(available, 'lowBattery')).toBe(false)
    expect(matchesFleetFilter(lowBattery, 'lowBattery')).toBe(true)
  })
})

describe('segmentWidths', () => {
  it('turns counts into percentages of the total', () => {
    const widths = segmentWidths([
      { status: 'dostepna', liczba: 3 },
      { status: 'w_uzyciu', liczba: 1 },
    ])
    expect(widths.map((w) => w.percent)).toEqual([75, 25])
  })

  it('gives zero widths when the fleet is empty', () => {
    const widths = segmentWidths([{ status: 'dostepna', liczba: 0 }])
    expect(widths[0]?.percent).toBe(0)
  })
})
