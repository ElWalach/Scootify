import { useQueryClient } from '@tanstack/react-query'
import { TriangleAlert } from 'lucide-react'
import { useState } from 'react'
import type { ReactNode } from 'react'
import { Link, Navigate } from 'react-router-dom'
import { ApiError } from '../../api/client'
import { ridesKeys, useActiveRide, useEndRide, usePauseRide, useResumeRide } from '../../api/rides'
import type { Ride } from '../../api/rides'
import { ScooterMap } from '../../components/map'
import { Badge, Button, EmptyState, ErrorState, Spinner } from '../../components/ui'
import { LG_QUERY, useMediaQuery } from '../../hooks/useMediaQuery'
import { formatDuration, formatKm, formatPLN, formatPercent } from '../../lib/format'
import { ClientPanel } from './ClientPanel'
import { EndRideDialog } from './ride/EndRideDialog'
import { elapsedSeconds, summaryPath, useNow } from './ride/utils'

const CONFLICT_MESSAGE = 'Przejazd jest już zakończony albo zmienił stan. Odświeżyliśmy dane.'
const GENERIC_MESSAGE = 'Nie udało się wykonać akcji. Spróbuj ponownie.'
const REFRESH_FAILED_MESSAGE = 'Nie udało się odświeżyć przejazdu. Dane mogą być nieaktualne.'

/** `/app/przejazd` – timer, cost, distance and battery of the running ride; pause, resume and end (spec K-1). */
export default function ActiveRidePage() {
  const activeRide = useActiveRide()
  // Kept here, not in the ride view: a 409 can make the ride disappear and the message must stay visible.
  const [message, setMessage] = useState<string | null>(null)
  // Set when the ride was ended: the page goes to the summary and never shows "no ride" on the way.
  const [endedRideId, setEndedRideId] = useState<number | null>(null)

  if (endedRideId !== null) return <Navigate to={summaryPath(endedRideId)} replace />

  const ride = activeRide.data
  if (!ride) {
    if (activeRide.isPending) {
      return (
        <Frame message={null}>
          <div className="flex justify-center py-12">
            <Spinner size={32} />
          </div>
        </Frame>
      )
    }
    if (activeRide.isError) {
      return (
        <Frame message={message}>
          <ErrorState
            message="Nie udało się pobrać aktywnego przejazdu."
            onRetry={() => activeRide.refetch()}
            headingLevel="h2"
          />
        </Frame>
      )
    }
    return (
      <Frame message={message}>
        <EmptyState
          title="Nie masz aktywnego przejazdu"
          description="Znajdź wolną hulajnogę na mapie i odblokuj ją."
          headingLevel="h2"
          action={
            <Button as={Link} to="/app" variant="outline">
              Znajdź hulajnogę
            </Button>
          }
        />
      </Frame>
    )
  }

  return (
    <RideView
      ride={ride}
      answeredAt={activeRide.dataUpdatedAt}
      refreshFailed={activeRide.isError}
      message={message}
      onMessage={setMessage}
      onEnded={setEndedRideId}
    />
  )
}

function Frame({ children, message }: { children: ReactNode; message: string | null }) {
  return (
    <div className="px-5 pt-6 pb-8 lg:mx-auto lg:max-w-5xl lg:px-8 lg:pt-8">
      <h1 className="sr-only">Aktywny przejazd</h1>
      {children}
      {message && (
        <p role="alert" className="text-body-ui text-danger-fg mt-4">
          {message}
        </p>
      )}
    </div>
  )
}

type RideViewProps = {
  ride: Ride
  /** When the last answer of `GET /api/rides/active` arrived (ms); the timer ticks from it. */
  answeredAt: number
  /** A refetch failed but the last ride is still known: keep the view and say the data may be stale. */
  refreshFailed: boolean
  message: string | null
  onMessage: (message: string | null) => void
  onEnded: (rideId: number) => void
}

function RideView({ ride, answeredAt, refreshFailed, message, onMessage, onEnded }: RideViewProps) {
  const now = useNow()
  const queryClient = useQueryClient()
  const pause = usePauseRide()
  const resume = useResumeRide()
  const end = useEndRide()
  const [endOpen, setEndOpen] = useState(false)
  const desktop = useMediaQuery(LG_QUERY)

  const paused = ride.status === 'wstrzymany'
  const toggling = pause.isPending || resume.isPending
  const elapsed = elapsedSeconds(ride.czasSek, answeredAt, now)

  const reportFailure = (err: unknown) => {
    if (err instanceof ApiError && err.status === 409) {
      onMessage(CONFLICT_MESSAGE)
      void queryClient.invalidateQueries({ queryKey: ridesKeys.active })
      return
    }
    onMessage(err instanceof Error ? err.message : GENERIC_MESSAGE)
  }

  const onToggle = async () => {
    onMessage(null)
    try {
      if (paused) await resume.mutateAsync(ride.id)
      else await pause.mutateAsync(ride.id)
    } catch (err) {
      reportFailure(err)
    }
  }

  const onEnd = async () => {
    onMessage(null)
    try {
      await end.mutateAsync(ride.id)
    } catch (err) {
      setEndOpen(false)
      reportFailure(err)
      return
    }
    onEnded(ride.id)
  }

  return (
    <div className="relative h-[calc(100dvh-4rem)] min-h-[32rem] overflow-hidden lg:flex">
      <h1 className="sr-only">Aktywny przejazd</h1>
      <div className="absolute inset-0 lg:relative lg:inset-auto lg:order-2 lg:min-w-0 lg:flex-1">
        <ScooterMap
          scooters={[ride.hulajnoga]}
          center={{ lat: ride.hulajnoga.szerokosc, lng: ride.hulajnoga.dlugosc }}
          showLegend={false}
          fill
        />
      </div>

      {/* Phones: `contents`, so the overlays stay positioned over the map. Desktop: the side panel next to it. */}
      <div className="lg:border-line contents lg:order-1 lg:flex lg:w-[380px] lg:shrink-0 lg:flex-col lg:gap-4 lg:overflow-y-auto lg:border-r lg:bg-white">
        <section
          aria-label="Stan przejazdu"
          className="rounded-card lg:border-line absolute inset-x-5 top-5 z-[1000] flex flex-col gap-4 bg-white p-5 shadow-md lg:static lg:z-auto lg:mx-5 lg:mt-5 lg:border lg:shadow-none"
        >
          <div className="flex items-center justify-between gap-3">
            <p className="text-ui text-ink">{paused ? 'Przejazd wstrzymany' : 'Przejazd w toku'}</p>
            <Badge tone={paused ? 'warning' : 'info'}>{paused ? 'Wstrzymany' : 'Aktywny'}</Badge>
          </div>
          <p className="text-h1 text-brand tabular-nums">{formatDuration(elapsed)}</p>
          <dl className="grid grid-cols-3 gap-2">
            <Stat label="Koszt" value={formatPLN(ride.kosztBiezacy ?? 0)} />
            <Stat label="Dystans" value={formatKm(ride.dystansKm)} />
            <Stat label="Bateria" value={formatPercent(ride.hulajnoga.bateria)} />
          </dl>
          {refreshFailed && (
            <p role="status" className="text-label text-warning-fg">
              {REFRESH_FAILED_MESSAGE}
            </p>
          )}
        </section>

        <ClientPanel label="Sterowanie przejazdem" presentation={desktop ? 'panel' : 'sheet'}>
          <div className="flex items-start gap-3">
            <span
              aria-hidden
              className="bg-warning-bg text-warning-fg flex size-9 shrink-0 items-center justify-center rounded-full"
            >
              <TriangleAlert size={18} />
            </span>
            <p className="text-body-ui text-ink">
              Zakończ przejazd w strefie parkowania, aby uniknąć opłaty 20 zł.
            </p>
          </div>

          {message && (
            <p role="alert" className="text-body-ui text-danger-fg mt-4">
              {message}
            </p>
          )}

          <div className="mt-5 flex gap-3">
            <Button
              variant="outline"
              className="flex-1 lg:whitespace-nowrap"
              loading={toggling}
              onClick={onToggle}
            >
              {paused ? 'Wznów' : 'Pauza'}
            </Button>
            <Button
              variant="dark"
              className="flex-1 lg:whitespace-nowrap"
              disabled={end.isPending}
              onClick={() => setEndOpen(true)}
            >
              Zakończ przejazd
            </Button>
          </div>

          <Link
            to={`/app/zglos-usterke?hulajnoga=${ride.hulajnoga.id}`}
            className="text-ui text-brand mt-4 inline-flex items-center gap-2"
          >
            <TriangleAlert aria-hidden size={16} />
            Problem z pojazdem? Zgłoś usterkę
          </Link>
        </ClientPanel>
      </div>

      <EndRideDialog
        open={endOpen}
        pending={end.isPending}
        onClose={() => setEndOpen(false)}
        onConfirm={onEnd}
      />
    </div>
  )
}

function Stat({ label, value }: { label: string; value: string }) {
  return (
    <div className="flex flex-col">
      <dt className="text-label text-muted">{label}</dt>
      <dd className="text-data text-ink">{value}</dd>
    </div>
  )
}
