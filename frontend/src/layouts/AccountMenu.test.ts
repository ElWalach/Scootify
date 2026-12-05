import { describe, expect, it } from 'vitest'
import { initialsOf } from './AccountMenu'

describe('initialsOf', () => {
  it.each([
    ['Anna Admin', 'AA'],
    ['Jan Maria Kowalski', 'JK'],
    ['  adam   serwis ', 'AS'],
    ['Madonna', 'M'],
    ['', '?'],
  ])('%j → %s', (name, initials) => {
    expect(initialsOf(name)).toBe(initials)
  })
})
