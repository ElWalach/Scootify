import type { ScooterStatus } from '../../../components/ui'

/**
 * Manual status changes an administrator may make (docs/api.md, "PATCH …/status"). `w_uzyciu` and `zarezerwowana`
 * are never set by hand: they come from a ride or a client, so they are not targets here.
 */
const ADMIN_TRANSITIONS: Record<ScooterStatus, ScooterStatus[]> = {
  dostepna: ['do_naladowania', 'w_serwisie'],
  w_uzyciu: ['dostepna', 'do_naladowania'],
  do_naladowania: ['dostepna', 'w_serwisie'],
  w_serwisie: ['dostepna', 'do_naladowania'],
  zarezerwowana: ['dostepna'],
}

/** Statuses a new scooter can be created with (`POST` rules). */
export const CREATE_STATUSES: ScooterStatus[] = ['dostepna', 'do_naladowania', 'w_serwisie']

/**
 * Whether the status radio `target` is selectable. `current` is the stored status, `null` while creating.
 * The current status always stays selectable (it is "no change").
 */
export function canSelectStatus(current: ScooterStatus | null, target: ScooterStatus): boolean {
  if (current === null) return CREATE_STATUSES.includes(target)
  return target === current || ADMIN_TRANSITIONS[current].includes(target)
}
