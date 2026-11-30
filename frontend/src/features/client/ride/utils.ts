import { useEffect, useState } from 'react'
import type { RideSettlement } from '../../../api/rides'
import type { Scooter } from '../../../api/types'
import { formatPLN } from '../../../lib/format'

/** Unlock steps shown after the rent succeeded (issue #25, design client-03). */
export const UNLOCK_STEPS = [
  'Połączono z pojazdem',
  'Weryfikacja środków w portfelu',
  'Zdejmowanie blokady koła',
  'Gotowe do jazdy',
] as const

export const UNLOCK_STEP_MS = 600

/** Where the client goes after a successful unlock. */
export const RIDE_PATH = '/app/przejazd'

/** Summary of a finished ride (router path). */
export const summaryPath = (rideId: number) => `/app/przejazd/${rideId}/podsumowanie`

/** `?next=` target for the wallet after `BRAK_SRODKOW` (WalletPage honours only `/app/...` paths). */
export const topUpPathFor = (scooterId: number) => `/app/portfel?next=/app/odblokuj/${scooterId}`

/**
 * Seconds shown by the ride timer: the `czasSek` of the last answer plus the time passed since that answer.
 * The browser clock is never compared with `rozpoczecie` (the server runs in Europe/Warsaw).
 */
export function elapsedSeconds(czasSek: number, answeredAtMs: number, nowMs: number): number {
  return czasSek + Math.max(0, Math.floor((nowMs - answeredAtMs) / 1000))
}

/** Current time, refreshed every `intervalMs` (drives the ride timer). */
export function useNow(intervalMs = 1000): number {
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    const id = setInterval(() => setNow(Date.now()), intervalMs)
    return () => clearInterval(id)
  }, [intervalMs])
  return now
}

/** `true` when the user asked for less motion (no animated delays then). */
export function prefersReducedMotion(): boolean {
  return (
    typeof window !== 'undefined' &&
    typeof window.matchMedia === 'function' &&
    window.matchMedia('(prefers-reduced-motion: reduce)').matches
  )
}

/** Exact, case-insensitive match of the typed code against `kodQr`. */
export function findScooterByCode(scooters: Scooter[], code: string): Scooter | undefined {
  const wanted = code.trim().toUpperCase()
  return scooters.find((s) => s.kodQr.toUpperCase() === wanted)
}

/** Rounds to grosz (cents) to avoid float noise such as 0.1 + 0.2. */
const money = (value: number) => Math.round(value * 100) / 100

const MINUS = '−'

export type SettlementRow = {
  key: 'odblokowanie' | 'jazda' | 'rabat' | 'strefa'
  label: string
  hint?: string
  value: string
  tone: 'default' | 'warning'
}

/**
 * Breakdown lines of the settlement, in display order (the total is shown separately). Rows with a zero amount
 * are left out, except the unlock fee and the ride itself, which are always shown.
 */
export function settlementRows(r: RideSettlement): SettlementRow[] {
  const paidMinutes = Math.max(0, r.minuty - r.zPakietu)
  const rows: SettlementRow[] = [
    {
      key: 'odblokowanie',
      label: 'Odblokowanie',
      value: formatPLN(r.odblokowanie),
      tone: 'default',
    },
    {
      key: 'jazda',
      label: 'Jazda',
      hint:
        r.zPakietu > 0
          ? `${paidMinutes} z ${r.minuty} min płatnych, reszta z pakietu lub abonamentu`
          : `${r.minuty} min`,
      value: formatPLN(money(paidMinutes * r.stawka)),
      tone: 'default',
    },
  ]
  if (r.rabat > 0) {
    rows.push({
      key: 'rabat',
      label: 'Rabat',
      value: `${MINUS}${formatPLN(r.rabat)}`,
      tone: 'default',
    })
  }
  if (r.oplataDodatkowa > 0) {
    rows.push({
      key: 'strefa',
      label: 'Opłata poza strefą parkowania',
      value: formatPLN(r.oplataDodatkowa),
      tone: 'warning',
    })
  }
  return rows
}
