import { formatPercent } from '../../lib/format'
import type { PinVariant, Scooter } from './types'

export const LOW_BATTERY_THRESHOLD = 20

/** Default status → pin mapping. Precedence: fault > in use > reserved > low battery > available. */
export function pinVariant(scooter: Pick<Scooter, 'status' | 'bateria'>): PinVariant {
  switch (scooter.status) {
    case 'w_serwisie':
      return 'fault'
    case 'w_uzyciu':
      return 'inUse'
    case 'zarezerwowana':
      return 'reserved'
    case 'do_naladowania':
      return 'lowBattery'
    default:
      return scooter.bateria < LOW_BATTERY_THRESHOLD ? 'lowBattery' : 'available'
  }
}

export const PIN_VARIANT_LABEL: Record<PinVariant, string> = {
  available: 'Dostępna',
  lowBattery: 'Niska bateria',
  fault: 'W serwisie',
  reserved: 'Zarezerwowana',
  inUse: 'W użyciu',
}

const GENERIC_LABEL: Record<PinVariant, string> = {
  available: 'Hulajnoga dostępna',
  lowBattery: 'Hulajnoga z niską baterią',
  fault: 'Hulajnoga w serwisie',
  reserved: 'Hulajnoga zarezerwowana',
  inUse: 'Hulajnoga w użyciu',
}

/**
 * Accessible name of a pin: "Hulajnoga SC-0427, bateria 82%".
 * With `hideDetails` (guests) only the generic state is exposed.
 */
export function scooterLabel(
  scooter: Pick<Scooter, 'kodQr' | 'bateria'>,
  variant: PinVariant,
  hideDetails = false,
): string {
  return hideDetails
    ? GENERIC_LABEL[variant]
    : `Hulajnoga ${scooter.kodQr}, bateria ${formatPercent(scooter.bateria)}`
}
