import { Battery, Bike, ChevronLeft, Wallet, Zap } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { ApiError } from '../../api/client'
import { RESERVATION_MS, useCancelReservation, useReserve } from '../../api/rides'
import type { Pricing, Scooter } from '../../api/types'
import { Button, Modal, StatusBadge } from '../../components/ui'
import { formatDuration, formatPLN, formatPercent } from '../../lib/format'
import { ClientPanel } from './ClientPanel'
import type { Presentation } from './ClientPanel'
import { formatDistance } from './mapFormat'

function Stat({ icon, value, label }: { icon: ReactNode; value: string; label: string }) {
  return (
    <div className="bg-surface rounded-card flex flex-1 flex-col items-center gap-1 px-2 py-3">
      <span aria-hidden className="text-brand">
        {icon}
      </span>
      <span className="text-data text-ink">{value}</span>
      <span className="text-label text-muted">{label}</span>
    </div>
  )
}

function useIntervalTick(callback: () => void) {
  const saved = useRef(callback)
  useEffect(() => {
    saved.current = callback
  })
  useEffect(() => {
    const id = setInterval(() => saved.current(), 1000)
    return () => clearInterval(id)
  }, [])
}

/** Remaining time of a held scooter; calls `onExpire` once when it reaches zero. */
function ReservationCountdown({ until, onExpire }: { until: number; onExpire: () => void }) {
  const [now, setNow] = useState(() => Date.now())
  const remaining = Math.max(0, until - now)
  // Tick once a second; the timer lives and dies with this component (mounted only while reserved).
  useIntervalTick(() => {
    const t = Date.now()
    setNow(t)
    if (t >= until) onExpire()
  })
  return (
    <p role="timer" className="text-ui text-brand">
      Rezerwacja wygaśnie za {formatDuration(Math.ceil(remaining / 1000))}
    </p>
  )
}

/** `modal` is the tablet form of the details (a dialog over the map); phones use a sheet, desktop a side panel. */
export type DetailsPresentation = Presentation | 'modal'

type ScooterDetailsSheetProps = {
  scooter: Scooter
  tariff: Pricing | undefined
  balance: number | undefined
  /** Epoch ms until which the caller holds THIS scooter, or `null`. */
  reservedUntil: number | null
  presentation: DetailsPresentation
  onReserved: (scooter: Scooter, until: number) => void
  onReleased: () => void
  onClose: () => void
}

/** Client-02: details of the selected scooter with reserve / cancel / unlock actions. */
export function ScooterDetailsSheet({
  scooter,
  tariff,
  balance,
  reservedUntil,
  presentation,
  onReserved,
  onReleased,
  onClose,
}: ScooterDetailsSheetProps) {
  const reserve = useReserve()
  const cancel = useCancelReservation()
  const error = reserve.error ?? cancel.error
  const message =
    error instanceof ApiError
      ? error.komunikat
      : error
        ? 'Coś poszło nie tak. Spróbuj ponownie.'
        : null
  const lowBalance =
    balance !== undefined && tariff !== undefined && balance < tariff.oplataOdblokowanie

  function onReserve() {
    cancel.reset()
    reserve.mutate(scooter.id, {
      onSuccess: () => onReserved(scooter, Date.now() + RESERVATION_MS),
    })
  }

  function onCancel() {
    reserve.reset()
    cancel.mutate(scooter.id, { onSuccess: onReleased })
  }

  const details = (
    <>
      <div className="mb-4 flex items-center gap-4">
        <span
          aria-hidden
          className="bg-danger-bg text-brand flex size-[72px] shrink-0 items-center justify-center rounded-2xl"
        >
          <Bike size={40} />
        </span>
        <div className="flex min-w-0 flex-col gap-1">
          <h2 className="text-h3 text-ink">
            {scooter.model.nazwa} · {scooter.kodQr}
          </h2>
          {/* No street addresses in the API yet – the zone name stands in for "nearest address". */}
          <p className="text-body-ui text-muted">
            {scooter.strefa.nazwa}
            {scooter.odleglosc !== undefined && ` · ${formatDistance(scooter.odleglosc)} od Ciebie`}
          </p>
          <div>
            <StatusBadge status={scooter.status} />
          </div>
        </div>
      </div>

      <div className="mb-4 flex gap-3">
        <Stat icon={<Battery size={20} />} value={formatPercent(scooter.bateria)} label="Bateria" />
        <Stat
          icon={<Zap size={20} />}
          value={`~${Math.round(scooter.zasiegKm)} km`}
          label="Zasięg"
        />
        <Stat
          icon={<Wallet size={20} />}
          value={tariff ? formatPLN(tariff.cena) : '–'}
          label="za minutę"
        />
      </div>

      <dl className="bg-warning-bg rounded-card text-body-ui mb-4 flex flex-col gap-2 p-4">
        <div className="flex justify-between">
          <dt className="text-muted">Opłata za odblokowanie</dt>
          <dd className="text-ink font-semibold">
            {tariff ? formatPLN(tariff.oplataOdblokowanie) : '–'}
          </dd>
        </div>
        <div className="flex justify-between">
          <dt className="text-muted">Saldo portfela</dt>
          <dd
            className={
              lowBalance ? 'text-danger-fg font-semibold' : 'text-success-fg font-semibold'
            }
          >
            {balance !== undefined ? formatPLN(balance) : '–'}
          </dd>
        </div>
      </dl>

      {message && (
        <p role="alert" className="text-body-ui text-danger-fg mb-3">
          {message}
        </p>
      )}

      <Button as={Link} to={`/app/odblokuj/${scooter.id}`} fullWidth className="mb-3">
        Odblokuj hulajnogę
      </Button>
      <div className="flex items-center gap-3">
        {reservedUntil !== null ? (
          <div className="flex flex-1 flex-col gap-2">
            <ReservationCountdown until={reservedUntil} onExpire={onReleased} />
            <Button
              variant="outline"
              className="lg:whitespace-nowrap"
              loading={cancel.isPending}
              onClick={onCancel}
            >
              Anuluj rezerwację
            </Button>
          </div>
        ) : (
          <Button
            variant="outline"
            className="flex-1 lg:whitespace-nowrap"
            loading={reserve.isPending}
            disabled={scooter.status !== 'dostepna'}
            onClick={onReserve}
          >
            Zarezerwuj 10 min
          </Button>
        )}
        <Button
          as={Link}
          to="/app/zglos-usterke"
          variant="ghost"
          className="flex-1 lg:whitespace-nowrap"
        >
          Zgłoś usterkę
        </Button>
      </div>
    </>
  )

  if (presentation === 'modal') {
    return (
      <Modal open onClose={onClose} title="Szczegóły hulajnogi">
        {details}
      </Modal>
    )
  }

  return (
    <>
      <button
        type="button"
        onClick={onClose}
        aria-label="Wróć do mapy"
        className="text-ink absolute top-4 left-5 z-[1000] flex size-11 items-center justify-center rounded-full bg-white shadow-md lg:static lg:m-5 lg:mb-0"
      >
        <ChevronLeft aria-hidden size={22} />
      </button>
      <ClientPanel label="Szczegóły hulajnogi" presentation={presentation} className="z-[1000]">
        {details}
      </ClientPanel>
    </>
  )
}
