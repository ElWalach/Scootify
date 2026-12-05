import clsx from 'clsx'
import { CircleAlert, Loader2, LockOpen, TriangleAlert, Volume2, Zap } from 'lucide-react'
import type { LucideIcon } from 'lucide-react'
import { useState } from 'react'
import { ApiError } from '../../../api/client'
import { useRunScooterTest, useScooterTests } from '../../../api/service/repairs'
import type { ScooterTest, ScooterTestResult } from '../../../api/service/repairs'
import { Badge, ErrorState, Spinner } from '../../../components/ui'
import { formatDateTime } from '../../../lib/format'
import { REMOTE_TESTS, testLabel } from './display'

const TEST_ICON: Record<ScooterTest, LucideIcon> = {
  sygnal: Volume2,
  swiatla: Zap,
  blokada: LockOpen,
  hamulec: TriangleAlert,
}

/** Last outcome per test: the run made on this screen, otherwise the newest entry of the history. */
type Outcomes = Partial<Record<ScooterTest, ScooterTestResult>>

/**
 * "Testy zdalne": four remote tests of the scooter, each run with `POST …/tests` (loading → OK / Błąd chip),
 * and the diagnostic history below the grid.
 */
export function RemoteTests({ scooterId }: { scooterId: number }) {
  const history = useScooterTests(scooterId)
  const run = useRunScooterTest(scooterId)
  const [outcomes, setOutcomes] = useState<Outcomes>({})
  const [running, setRunning] = useState<ScooterTest | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [announcement, setAnnouncement] = useState('')

  const entries = history.data?.elementy ?? []
  const outcomeOf = (test: ScooterTest) =>
    outcomes[test]?.wynik ?? entries.find((entry) => entry.test === test)?.wynik

  const runTest = async (test: ScooterTest) => {
    setError(null)
    setAnnouncement('')
    setRunning(test)
    try {
      const result = await run.mutateAsync(test)
      setOutcomes((prev) => ({ ...prev, [test]: result }))
      setAnnouncement(
        `${testLabel(test)}: ${result.wynik === 'ok' ? 'test zaliczony' : 'test nie został zaliczony'}.`,
      )
    } catch (failure) {
      setError(
        failure instanceof ApiError
          ? failure.komunikat
          : 'Nie udało się uruchomić testu. Spróbuj ponownie.',
      )
    } finally {
      setRunning(null)
    }
  }

  return (
    <div className="flex flex-col gap-4">
      <ul aria-label="Testy zdalne" className="grid grid-cols-2 gap-3">
        {REMOTE_TESTS.map(({ test, label }) => {
          const Icon = TEST_ICON[test]
          const outcome = outcomeOf(test)
          const busy = running === test
          return (
            <li key={test}>
              <button
                type="button"
                disabled={running !== null}
                aria-busy={busy || undefined}
                onClick={() => runTest(test)}
                className={clsx(
                  'rounded-card focus-visible:outline-brand flex h-full w-full items-center gap-3 border bg-white p-3 text-left disabled:cursor-wait',
                  outcome === 'blad' ? 'border-danger-fg' : 'border-line',
                )}
              >
                <span
                  aria-hidden
                  className={clsx(
                    'flex size-10 shrink-0 items-center justify-center rounded-full',
                    outcome === 'blad' ? 'bg-danger-bg text-danger-fg' : 'bg-surface text-ink',
                  )}
                >
                  <Icon size={18} />
                </span>
                <span className="flex min-w-0 flex-col items-start gap-1">
                  <span className="text-body-ui text-ink">{label}</span>
                  <TestOutcome busy={busy} outcome={outcome} />
                </span>
              </button>
            </li>
          )
        })}
      </ul>

      <p role="status" className="text-body-ui text-muted min-h-5">
        {announcement}
      </p>
      {error && (
        <p role="alert" className="text-body-ui text-danger-fg">
          {error}
        </p>
      )}

      <section aria-labelledby="historia-testow" className="flex flex-col gap-2">
        <h3 id="historia-testow" className="text-ui text-ink">
          Historia testów
        </h3>
        {history.isPending && <Spinner size={20} />}
        {history.isError && !history.data && (
          <ErrorState
            title="Nie udało się pobrać historii"
            message="Spróbuj ponownie za chwilę."
            onRetry={() => history.refetch()}
          />
        )}
        {history.data && entries.length === 0 && (
          <p className="text-body-ui text-muted">Brak wykonanych testów.</p>
        )}
        {entries.length > 0 && (
          <ul aria-label="Historia testów" className="flex flex-col gap-2">
            {entries.map((entry) => (
              <li
                key={entry.id}
                className="rounded-card border-line flex items-center justify-between gap-3 border bg-white px-4 py-3"
              >
                <span className="flex min-w-0 flex-col">
                  <span className="text-body-ui text-ink">{testLabel(entry.test)}</span>
                  <span className="text-label text-muted">
                    {`${formatDateTime(entry.wykonano)}${entry.serwisant ? ` · ${entry.serwisant.imieNazwisko}` : ''}`}
                  </span>
                </span>
                <OutcomeChip outcome={entry.wynik} />
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  )
}

function TestOutcome({ busy, outcome }: { busy: boolean; outcome: 'ok' | 'blad' | undefined }) {
  if (busy) {
    return (
      <span className="text-label text-muted inline-flex items-center gap-1">
        <Loader2 aria-hidden size={12} className="animate-spin" />
        Testowanie…
      </span>
    )
  }
  if (outcome) return <OutcomeChip outcome={outcome} />
  return <span className="text-label text-info-fg font-semibold">Wyślij</span>
}

function OutcomeChip({ outcome }: { outcome: 'ok' | 'blad' }) {
  return outcome === 'ok' ? (
    <Badge tone="success" dot={false}>
      OK
    </Badge>
  ) : (
    <Badge tone="danger" dot={false}>
      <CircleAlert aria-hidden size={12} />
      Błąd
    </Badge>
  )
}
