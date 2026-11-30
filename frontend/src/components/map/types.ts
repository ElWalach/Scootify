import type { ScooterStatus } from '../ui'

/** Shapes mirror docs/api.md (issues #12/#13). #11 may later move them to `src/api/types.ts`. */
export type LatLng = { lat: number; lng: number }

export type Scooter = {
  id: number
  kodQr: string
  status: ScooterStatus
  /** Battery level, 0–100. */
  bateria: number
  szerokosc: number
  dlugosc: number
  zasiegKm: number
  model: { id: number; producent: string; nazwa: string; maxPredkosc: number }
  strefa: { id: number; nazwa: string; typ: ZoneType }
  /** Distance in metres, only when the list was requested with lat/lng. */
  odleglosc?: number
}

export type ZoneType = 'parkowanie' | 'popyt' | 'obszar'

export type Zone = {
  id: number
  nazwa: string
  typ: ZoneType
  /** Polygon ring as `[lat, lng]` pairs. */
  wielokat: [number, number][]
  liczbaHulajnog?: number
}

export type PinVariant = 'available' | 'lowBattery' | 'fault' | 'reserved' | 'inUse'
