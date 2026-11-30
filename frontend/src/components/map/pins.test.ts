import { describe, expect, it } from 'vitest'
import { pinHtml } from './pinIcon'
import { pinVariant, scooterLabel } from './pins'
import { zoneStyle } from './zones'
import type { PinVariant } from './types'
import type { ScooterStatus } from '../ui'

describe('pinVariant', () => {
  it.each<[ScooterStatus, number, PinVariant]>([
    ['dostepna', 82, 'available'],
    ['dostepna', 20, 'available'],
    ['dostepna', 19, 'lowBattery'],
    ['do_naladowania', 80, 'lowBattery'],
    ['w_serwisie', 5, 'fault'],
    ['w_uzyciu', 5, 'inUse'],
    ['zarezerwowana', 5, 'reserved'],
  ])('%s with %i%% battery → %s', (status, bateria, expected) => {
    expect(pinVariant({ status, bateria })).toBe(expected)
  })
})

describe('scooterLabel', () => {
  const scooter = { kodQr: 'SC-0427', bateria: 82 }

  it('names code and battery', () => {
    expect(scooterLabel(scooter, 'available')).toBe('Hulajnoga SC-0427, bateria 82%')
  })

  it('is generic when details are hidden', () => {
    expect(scooterLabel(scooter, 'available', true)).toBe('Hulajnoga dostępna')
    expect(scooterLabel(scooter, 'lowBattery', true)).toBe('Hulajnoga z niską baterią')
  })
})

describe('pinHtml', () => {
  it('renders an accessible svg glyph using token variables only', () => {
    const html = pinHtml('fault', 'Hulajnoga SC-1, bateria 50%')
    expect(html).toContain('scootify-glyph--fault')
    expect(html).toContain('role="img"')
    expect(html).toContain('aria-label="Hulajnoga SC-1, bateria 50%"')
    expect(html).toContain('<svg')
    expect(html).not.toMatch(/#[0-9a-f]{3,8}\b/i)
  })
})

describe('zoneStyle', () => {
  it('colours zones by type with token variables', () => {
    expect(zoneStyle('parkowanie').color).toBe('var(--color-success-fg)')
    expect(zoneStyle('popyt').color).toBe('var(--color-accent)')
    expect(zoneStyle('obszar')).toMatchObject({ color: 'var(--color-brand)', dashArray: '8 6' })
  })
})
