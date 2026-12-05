import { describe, expect, it } from 'vitest'
import type { ScooterStatus } from '../../../components/ui'
import { canSelectStatus } from './statusTransitions'

const ALL: ScooterStatus[] = [
  'dostepna',
  'zarezerwowana',
  'w_uzyciu',
  'do_naladowania',
  'w_serwisie',
]

const selectable = (current: ScooterStatus | null) => ALL.filter((s) => canSelectStatus(current, s))

describe('canSelectStatus (docs/api.md PATCH …/status, admin rules)', () => {
  it('offers only the allowed targets from an available scooter', () => {
    expect(selectable('dostepna')).toEqual(['dostepna', 'do_naladowania', 'w_serwisie'])
  })

  it('never offers manual w_uzyciu or zarezerwowana', () => {
    for (const from of ALL) {
      expect(canSelectStatus(from, 'w_uzyciu') === (from === 'w_uzyciu')).toBe(true)
      expect(canSelectStatus(from, 'zarezerwowana') === (from === 'zarezerwowana')).toBe(true)
    }
  })

  it('takes a scooter in service back to available or to charging only', () => {
    expect(selectable('w_serwisie')).toEqual(['dostepna', 'do_naladowania', 'w_serwisie'])
  })

  it('a reserved scooter can only be released', () => {
    expect(selectable('zarezerwowana')).toEqual(['dostepna', 'zarezerwowana'])
  })

  it('while creating only the statuses of the POST rules are offered', () => {
    expect(selectable(null)).toEqual(['dostepna', 'do_naladowania', 'w_serwisie'])
  })
})
