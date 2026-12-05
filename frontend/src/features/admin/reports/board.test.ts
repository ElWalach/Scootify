import { describe, expect, it } from 'vitest'
import { formatAge, initials } from './board'
import { parseIds } from './CreateTaskModal'

describe('formatAge', () => {
  const now = new Date(2026, 10, 12, 10, 0, 0)
  const at = (d: Date) =>
    `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}T${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}:00`

  it('shows minutes, hours, "wczoraj" and then the day', () => {
    expect(formatAge(at(new Date(now.getTime() - 12 * 60_000)), now)).toBe('12 min')
    expect(formatAge(at(new Date(now.getTime() - 2 * 3_600_000)), now)).toBe('2 h')
    expect(formatAge(at(new Date(2026, 10, 11, 18, 0)), now)).toBe('wczoraj')
    expect(formatAge(at(new Date(2026, 10, 3, 9, 0)), now)).toBe('03.11')
  })
})

describe('board helpers', () => {
  it('takes up to two initials', () => {
    expect(initials('Tomasz Wójcik')).toBe('TW')
    expect(initials('Anna Maria Nowak')).toBe('AM')
  })

  it('parses scooter ids: distinct positive integers separated by commas or spaces', () => {
    expect(parseIds('3, 4 4,5')).toEqual([3, 4, 5])
    expect(parseIds('')).toEqual([])
    expect(parseIds('3, x')).toBeNull()
    expect(parseIds('0')).toBeNull()
  })
})
