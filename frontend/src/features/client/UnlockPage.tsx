import { Lock } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { Link, Navigate, useNavigate, useParams } from 'react-router-dom'
import { useWallet } from '../../api/account'
import { ApiError } from '../../api/client'
import { usePricing, useScooter } from '../../api/catalog'
import { useActiveRide, useRentScooter } from '../../api/rides'
import { Button, EmptyState, ErrorState, Spinner } from '../../components/ui'
import { formatPLN, formatPercent } from '../../lib/format'
import { UnlockSteps } from './ride/UnlockSteps'
import {
  RIDE_PATH,
  UNLOCK_STEP_MS,
  UNLOCK_STEPS,
  prefersReducedMotion,
  topUpPathFor,
} from './ride/utils'

/** Only these statuses can be rented (a reservation of the caller is shown as `zarezerwowana`). */
const RENTABLE_STATUSES = ['dostepna', 'zarezerwowana']

/** `/app/odblokuj/:id` – price and balance first, confirm, then `rent` and the animated unlock steps. */
export default function UnlockPage() {
  const { id } = useParams()
  const scooterId = Number(id)
  const validId = Number.isInteger(scooterId) && scooterId > 0
  const navigate = useNavigate()

  const activeRide = useActiveRide()
  const scooterQuery = useScooter(validId ? scooterId : undefined)
  const pricing = usePricing()
  const wallet = useWallet()
  const rent = useRentScooter()

  const [unlocking, setUnlocking] = useState(false)
  const [rentDone, setRentDone] = useState(false)
  const [completed, setCompleted] = useState(0)
  const [error, setError] = useState<unknown>(null)
  // Guards a double click: the rent request is sent once per mount.
  const startedRef = useRef(false)

  // The animated steps start only after the rent succeeded (never for a failed or pending request).
  useEffect(() => {
    if (!rentDone) return
    let index = 0
    let timer: ReturnType<typeof setTimeout>
    const step = () => {
      index += 1
      setCompleted(index)
      timer = setTimeout(
        index < UNLOCK_STEPS.length ? step : () => navigate(RIDE_PATH, { replace: true }),
        UNLOCK_STEP_MS,
      )
    }
    timer = setTimeout(step, UNLOCK_STEP_MS)
    return () => clearTimeout(timer)
  }, [rentDone, navigate])

  // A ride that was already running before this screen opened sends the user to it. During the unlock the
  // active ride becomes known from the rent response, which must not redirect.
  if (activeRide.data && !unlocking) return <Navigate to={RIDE_PATH} replace />

  const onConfirm = async () => {
    if (startedRef.current || !validId) return
    startedRef.current = true
    setError(null)
    setUnlocking(true)
    try {
      await rent.mutateAsync(scooterId)
    } catch (err) {
      startedRef.current = false
      setUnlocking(false)
      setError(err)
      return
    }
    if (prefersReducedMotion()) {
      navigate(RIDE_PATH, { replace: true })
      return
    }
    setRentDone(true)
  }

  if (!validId || (scooterQuery.isError && !unlocking && isNotFound(scooterQuery.error))) {
    return (
      <div className="px-5 pt-6 pb-8 lg:mx-auto lg:w-full lg:max-w-5xl lg:px-8 lg:pt-8">
        <EmptyState
          title="Nie znaleziono hulajnogi"
          description="Ta hulajnoga nie istnieje albo jest już zarezerwowana przez kogoś innego."
          action={
            <Button as={Link} to="/app/odblokuj" variant="outline">
              Wpisz inny kod
            </Button>
          }
        />
      </div>
    )
  }

  if (scooterQuery.isError && !unlocking) {
    return (
      <div className="px-5 pt-6 pb-8 lg:mx-auto lg:w-full lg:max-w-5xl lg:px-8 lg:pt-8">
        <ErrorState
          message="Nie udało się pobrać hulajnogi."
          onRetry={() => void scooterQuery.refetch()}
        />
      </div>
    )
  }

  if (activeRide.isPending || scooterQuery.isPending || pricing.isPending || wallet.isPending) {
    return (
      <div className="flex justify-center py-12">
        <Spinner size={32} />
      </div>
    )
  }

  const scooter = scooterQuery.data
  if (!scooter) return null

  const details = `${scooter.kodQr} · ${scooter.model.nazwa}`

  if (unlocking) {
    return (
      <div className="flex flex-col items-center gap-6 px-5 pt-10 pb-8 lg:mx-auto lg:w-full lg:max-w-5xl lg:px-8 lg:pt-8">
        <h1 className="text-h2 text-brand text-center">Odblokowywanie…</h1>
        <p className="text-body-ui text-muted">{details}</p>
        <span
          aria-hidden
          className="border-brand flex size-40 items-center justify-center rounded-full border-2 motion-safe:animate-pulse"
        >
          <Lock size={40} className="text-brand" />
        </span>
        <div className="w-full max-w-sm">
          <UnlockSteps completed={completed} />
        </div>
      </div>
    )
  }

  if (pricing.isError || wallet.isError) {
    return (
      <div className="px-5 pt-6 pb-8 lg:mx-auto lg:w-full lg:max-w-5xl lg:px-8 lg:pt-8">
        <ErrorState
          message="Nie udało się pobrać cennika lub salda portfela."
          onRetry={() => {
            void pricing.refetch()
            void wallet.refetch()
          }}
        />
      </div>
    )
  }

  const tariff = pricing.data?.find((p) => p.typ === 'minutowy')
  const message = error instanceof Error ? error.message : null
  const errorCode = error instanceof ApiError ? error.kod : null
  const rentable = RENTABLE_STATUSES.includes(scooter.status)

  return (
    <div className="flex flex-col gap-6 px-5 pt-6 pb-8 lg:mx-auto lg:w-full lg:max-w-5xl lg:px-8 lg:pt-8">
      <h1 className="text-h2 text-brand">Odblokuj hulajnogę</h1>

      <section
        aria-label="Wybrana hulajnoga"
        className="bg-surface rounded-card flex flex-col gap-1 p-4"
      >
        <p className="text-ui text-ink">{scooter.kodQr}</p>
        <p className="text-body-ui text-muted">
          {scooter.model.producent} {scooter.model.nazwa} · bateria {formatPercent(scooter.bateria)}
        </p>
      </section>

      <dl className="rounded-card border-line flex flex-col gap-3 border p-4">
        <div className="flex items-center justify-between">
          <dt className="text-body-ui text-muted">Opłata za odblokowanie</dt>
          <dd className="text-data text-ink">
            {tariff ? formatPLN(tariff.oplataOdblokowanie) : '–'}
          </dd>
        </div>
        <div className="flex items-center justify-between">
          <dt className="text-body-ui text-muted">Cena za minutę</dt>
          <dd className="text-data text-ink">{tariff ? formatPLN(tariff.cena) : '–'}</dd>
        </div>
        <div className="flex items-center justify-between">
          <dt className="text-body-ui text-muted">Saldo portfela</dt>
          <dd className="text-data text-ink">{wallet.data ? formatPLN(wallet.data.saldo) : '–'}</dd>
        </div>
      </dl>

      {!rentable && (
        <p role="status" className="text-body-ui text-danger-fg">
          Ta hulajnoga jest teraz niedostępna.
        </p>
      )}

      {message && (
        <div role="alert" className="flex flex-col gap-3">
          <p className="text-body-ui text-danger-fg">{message}</p>
          {errorCode === 'BRAK_SRODKOW' && (
            <Button as={Link} to={topUpPathFor(scooterId)} variant="outline" fullWidth>
              Doładuj portfel
            </Button>
          )}
        </div>
      )}

      <div className="flex flex-col gap-3">
        <Button fullWidth disabled={!rentable} onClick={onConfirm}>
          Odblokuj hulajnogę
        </Button>
        <Button as={Link} to="/app" variant="ghost" fullWidth>
          Anuluj
        </Button>
      </div>
    </div>
  )
}

/** Only a 404 means "no such scooter"; other failures get a retry instead. */
function isNotFound(error: unknown): boolean {
  return error instanceof ApiError && error.status === 404
}
