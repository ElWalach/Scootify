import { BatteryMedium, Check, CircleHelp, Truck } from 'lucide-react'
import { useState } from 'react'
import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'
import type { UseQueryResult } from '@tanstack/react-query'
import { ApiError } from '../../../api/client'
import { useBatterySwap, usePickup } from '../../../api/service/scooters'
import type { ScooterDetail } from '../../../api/service/scooters'
import type { ServiceTask } from '../../../api/service/tasks'
import { Button, Modal, PriorityBadge, ReportStatusBadge, Spinner } from '../../../components/ui'
import { categoryLabel } from '../../client/reports/categories'
import { taskTitle } from '../tasks/display'

type ScooterSheetProps = {
  /** The scanned or typed code, shown while the lookup runs. */
  code: string
  lookup: UseQueryResult<ScooterDetail, Error>
  onRescan: () => void
}

/** White sheet under the viewfinder: the lookup result, or why there is none. */
export function ScooterSheet({ code, lookup, onRescan }: ScooterSheetProps) {
  if (lookup.isPending) {
    return (
      <Sheet label="Wyszukiwanie hulajnogi">
        <div className="flex items-center gap-3">
          <Spinner size={20} label={`Szukam hulajnogi ${code}`} />
          <p className="text-body-ui text-muted">Szukam hulajnogi {code}…</p>
        </div>
      </Sheet>
    )
  }

  if (lookup.isError) {
    const notFound = lookup.error instanceof ApiError && lookup.error.status === 404
    return (
      <Sheet label="Brak wyniku">
        <div role="alert" className="flex flex-col gap-2">
          <h2 className="text-h3 text-ink">
            {notFound ? 'Nie znaleziono hulajnogi' : 'Nie udało się sprawdzić hulajnogi'}
          </h2>
          <p className="text-body-ui text-muted">
            {notFound
              ? `Nie ma hulajnogi o kodzie „${code}”. Sprawdź kod i spróbuj ponownie.`
              : 'Sprawdź połączenie i spróbuj ponownie.'}
          </p>
        </div>
        <div className="flex flex-wrap gap-3">
          {!notFound && (
            <Button variant="outline" onClick={() => lookup.refetch()}>
              Spróbuj ponownie
            </Button>
          )}
          <Button onClick={onRescan}>Skanuj ponownie</Button>
        </div>
      </Sheet>
    )
  }

  return <ScooterCard scooter={lookup.data} onRescan={onRescan} />
}

function ScooterCard({ scooter, onRescan }: { scooter: ScooterDetail; onRescan: () => void }) {
  const swap = useBatterySwap()
  const pickup = usePickup()
  const [confirm, setConfirm] = useState<ConfirmAction | null>(null)
  const [done, setDone] = useState<string | null>(null)
  const [failure, setFailure] = useState<string | null>(null)
  const pending = swap.isPending || pickup.isPending

  const run = (action: ConfirmAction) => {
    const mutation = action === 'swap' ? swap : pickup
    setDone(null)
    setFailure(null)
    mutation.mutate(scooter.id, {
      onSuccess: () => {
        setConfirm(null)
        setDone(
          action === 'swap'
            ? 'Bateria wymieniona na 100%. Zadanie baterii zamknięte.'
            : 'Hulajnoga pobrana do vana. Status: W serwisie.',
        )
      },
      onError: (error) => {
        setConfirm(null)
        setFailure(
          error instanceof ApiError
            ? error.komunikat
            : 'Nie udało się wykonać akcji. Spróbuj ponownie.',
        )
      },
    })
  }

  const model = scooter.model ? `${scooter.model.producent} ${scooter.model.nazwa} · ` : ''
  const zone = scooter.strefa?.nazwa ?? 'poza strefą'

  return (
    <Sheet label="Znaleziona hulajnoga">
      <div className="flex items-center gap-4">
        <span
          aria-hidden
          className="bg-success-bg text-success-fg flex size-10 shrink-0 items-center justify-center rounded-full"
        >
          <Check size={20} />
        </span>
        <div className="flex min-w-0 flex-col">
          <h2 className="text-h3 text-ink">Wykryto: {scooter.kodQr}</h2>
          <p className="text-body-ui text-muted">
            {`${model}bateria ${scooter.bateria}% · ${zone}`}
          </p>
        </div>
      </div>

      {done && (
        <p
          role="status"
          className="rounded-btn bg-success-bg text-success-fg text-body-ui px-3 py-2"
        >
          {done}
        </p>
      )}
      {failure && (
        <p role="alert" className="text-body-ui text-danger-fg">
          {failure}
        </p>
      )}

      <div className="grid grid-cols-2 gap-3">
        <button
          type="button"
          disabled={pending}
          onClick={() => setConfirm('swap')}
          className="bg-accent text-ink rounded-card flex min-h-20 flex-col items-center justify-center gap-2 px-3 py-4 text-center font-semibold transition-opacity hover:opacity-90 disabled:opacity-60"
        >
          <BatteryMedium aria-hidden size={24} />
          Wymień baterię
        </button>
        <button
          type="button"
          disabled={pending}
          onClick={() => setConfirm('pickup')}
          className="bg-ink rounded-card flex min-h-20 flex-col items-center justify-center gap-2 px-3 py-4 text-center font-semibold text-white transition-opacity hover:opacity-90 disabled:opacity-60"
        >
          <Truck aria-hidden size={24} />
          Pobierz do vana
        </button>
      </div>
      <p className="text-label text-muted flex items-center justify-center gap-2">
        <CircleHelp aria-hidden size={14} />
        „Pobierz do vana” zmieni status na: W serwisie
      </p>

      {scooter.zadania.length > 0 && (
        <Group title="Otwarte zadania">
          <ul aria-label="Otwarte zadania" className="flex flex-col gap-2">
            {scooter.zadania.map((task) => (
              <TaskLine key={task.id} task={task} />
            ))}
          </ul>
        </Group>
      )}

      {scooter.zgloszenia.length > 0 && (
        <Group title="Zgłoszenia">
          <ul aria-label="Zgłoszenia" className="flex flex-col gap-2">
            {scooter.zgloszenia.map((report) => (
              <li key={report.id} className="flex flex-wrap items-center justify-between gap-2">
                <span className="text-body-ui flex items-center gap-2">
                  {categoryLabel(report.kategoria)}
                  <ReportStatusBadge status={report.status} />
                </span>
                <Button as={Link} to={`/serwis/naprawy/${report.id}`} variant="outline" size="sm">
                  Diagnostyka
                </Button>
              </li>
            ))}
          </ul>
        </Group>
      )}

      <Button variant="ghost" onClick={onRescan} className="self-center">
        Skanuj kolejną hulajnogę
      </Button>

      <ConfirmDialog
        action={confirm}
        code={scooter.kodQr}
        pending={pending}
        onCancel={() => setConfirm(null)}
        onConfirm={run}
      />
    </Sheet>
  )
}

type ConfirmAction = 'swap' | 'pickup'

const CONFIRM_COPY: Record<ConfirmAction, { title: string; text: (code: string) => string }> = {
  swap: {
    title: 'Wymienić baterię?',
    text: (code) =>
      `Bateria hulajnogi ${code} zostanie naładowana do 100%, a otwarte zadania baterii – zamknięte.`,
  },
  pickup: {
    title: 'Pobrać do vana?',
    text: (code) =>
      `Hulajnoga ${code} zostanie pobrana do serwisu, a status zmieni się na „W serwisie”.`,
  },
}

function ConfirmDialog({
  action,
  code,
  pending,
  onCancel,
  onConfirm,
}: {
  action: ConfirmAction | null
  code: string
  pending: boolean
  onCancel: () => void
  onConfirm: (action: ConfirmAction) => void
}) {
  const copy = action ? CONFIRM_COPY[action] : null
  return (
    <Modal open={action !== null} onClose={onCancel} title={copy?.title ?? ''}>
      <p className="text-body-ui text-muted">{copy?.text(code)}</p>
      <div className="mt-6 flex justify-end gap-3">
        <Button variant="outline" onClick={onCancel} disabled={pending}>
          Anuluj
        </Button>
        <Button loading={pending} onClick={() => action && onConfirm(action)}>
          Potwierdź
        </Button>
      </div>
    </Modal>
  )
}

function TaskLine({ task }: { task: ServiceTask }) {
  return (
    <li className="flex items-center justify-between gap-2">
      <span className="text-body-ui">{taskTitle(task)}</span>
      <PriorityBadge priority={task.priorytet} />
    </li>
  )
}

function Group({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className="border-line flex flex-col gap-2 border-t pt-4">
      <h3 className="text-label text-muted">{title}</h3>
      {children}
    </section>
  )
}

function Sheet({ label, children }: { label: string; children: ReactNode }) {
  return (
    <section
      aria-label={label}
      className="rounded-t-map text-ink lg:rounded-card -mx-5 flex flex-col gap-5 bg-white px-5 pt-3 pb-6 shadow-xl lg:mx-0 lg:shadow-md"
    >
      <div aria-hidden className="bg-line mx-auto h-1 w-10 rounded-full" />
      {children}
    </section>
  )
}
