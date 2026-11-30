import type { PathOptions } from 'leaflet'
import type { ZoneType } from './types'

/** Leaflet path styles per zone type. Token CSS variables only (resolved by the browser). */
export function zoneStyle(typ: ZoneType): PathOptions {
  switch (typ) {
    case 'parkowanie':
      return {
        color: 'var(--color-success-fg)',
        weight: 2,
        fillColor: 'var(--color-success-fg)',
        fillOpacity: 0.18,
      }
    case 'popyt':
      return {
        color: 'var(--color-accent)',
        weight: 2,
        fillColor: 'var(--color-accent)',
        fillOpacity: 0.25,
      }
    case 'obszar':
      return {
        color: 'var(--color-brand)',
        weight: 2,
        dashArray: '8 6',
        fillColor: 'var(--color-brand)',
        fillOpacity: 0.05,
      }
  }
}

export const ZONE_TYPE_LABEL: Record<ZoneType, string> = {
  parkowanie: 'Strefa parkowania',
  popyt: 'Strefa popytu',
  obszar: 'Obszar działania',
}
