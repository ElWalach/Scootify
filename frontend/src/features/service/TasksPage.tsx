import { useState } from 'react'
import { useServiceSummary, useServiceTasks } from '../../api/service/tasks'
import type { ServiceTask, ServiceTasksQuery, ServiceTaskStatus } from '../../api/service/tasks'
import {
  Badge,
  Button,
  Chip,
  EmptyState,
  ErrorState,
  PriorityBadge,
  Spinner,
  Tabs,
} from '../../components/ui'
import type { BadgeTone } from '../../components/ui'
import {
  formatDistance,
  isOpenTask,
  taskSubtitle,
  taskTitle,
  TASK_TYPE_ICON,
} from './tasks/display'
import { useServiceLocation, useStartServiceTask } from './tasks/hooks'
import { PRIORITY_ICON_TONE, TaskRow } from './tasks/TaskRow'
import { useIsDesktop } from './useIsDesktop'

type StatusTab = 'otwarte' | 'w_toku' | 'wykonane'

const STATUS_TABS: { id: StatusTab; label: string }[] = [
  { id: 'otwarte', label: 'Otwarte' },
  { id: 'w_toku', label: 'W toku' },
  { id: 'wykonane', label: 'Wykonane' },
]

const TYPE_CHIPS: { label: string; typ?: ServiceTasksQuery['typ'] }[] = [
  { label: 'Wszystkie' },
  { label: 'Bateria', typ: 'bateria' },
  { label: 'Naprawy', typ: 'naprawa' },
  { label: 'Relokacja', typ: 'relokacja' },
]

/** Status column of the desktop table. */
const STATUS_BADGE: Record<ServiceTaskStatus, { label: string; tone: BadgeTone }> = {
  otwarte: { label: 'Otwarte', tone: 'neutral' },
  w_toku: { label: 'W toku', tone: 'info' },
  wykonane: { label: 'Wykonane', tone: 'success' },
  anulowane: { label: 'Anulowane', tone: 'neutral' },
}

/** Serwis-02 · Lista zadań: today's progress, tabs by status, type chips and the list sorted by priority and distance. */
export default function TasksPage() {
  const [status, setStatus] = useState<StatusTab>('otwarte')
  const [typ, setTyp] = useState<ServiceTasksQuery['typ']>(undefined)
  const isDesktop = useIsDesktop()
  const location = useServiceLocation()
  const summary = useServiceSummary()
  const tasks = useServiceTasks({
    status,
    typ,
    lat: location.lat,
    lng: location.lng,
    liczba: 100,
  })
  const { startTask, startingId, error, notice } = useStartServiceTask()

  const rows = tasks.data?.elementy ?? []

  return (
    <div className="bg-surface flex min-h-[calc(100dvh-4rem)] flex-col gap-5 px-5 pt-8 pb-8 lg:mx-auto lg:min-h-dvh lg:max-w-6xl lg:px-8 lg:pt-8">
      <h1 className="text-h2 text-brand">Zadania na dziś</h1>

      {summary.data && (
        <section
          aria-label="Postęp zmiany"
          className="bg-ink rounded-card flex flex-col gap-3 px-5 py-4 text-white lg:max-w-md"
        >
          <div className="flex items-center justify-between gap-3">
            <span className="text-body-ui text-line">Postęp zmiany</span>
            <span className="text-h3 text-accent">
              {`${summary.data.wykonaneDzis} / ${summary.data.wszystkieDzis}`}
            </span>
          </div>
          <ProgressBar done={summary.data.wykonaneDzis} total={summary.data.wszystkieDzis} />
        </section>
      )}

      <div className="flex flex-col gap-4">
        <Tabs
          label="Status zadań"
          items={STATUS_TABS}
          value={status}
          onChange={(id) => setStatus(id as StatusTab)}
        />

        <div
          role="group"
          aria-label="Typ zadania"
          className="-mx-5 flex gap-2 overflow-x-auto px-5 lg:mx-0 lg:flex-wrap lg:overflow-visible lg:px-0"
        >
          {TYPE_CHIPS.map((chip) => (
            <Chip
              key={chip.label}
              pressed={typ === chip.typ}
              onClick={() => setTyp(chip.typ)}
              className="shrink-0"
            >
              {chip.label}
            </Chip>
          ))}
        </div>
      </div>

      {error && (
        <p role="alert" className="text-body-ui text-danger-fg">
          {error}
        </p>
      )}
      {notice && (
        <p role="status" className="text-body-ui text-success-fg">
          {notice}
        </p>
      )}

      {tasks.isPending && (
        <div className="flex justify-center py-12">
          <Spinner size={32} />
        </div>
      )}
      {tasks.isError && !tasks.data && (
        <ErrorState
          title="Nie udało się pobrać zadań"
          message="Nie udało się pobrać listy zadań. Spróbuj ponownie."
          onRetry={() => tasks.refetch()}
          headingLevel="h2"
        />
      )}
      {tasks.data && rows.length === 0 && (
        <EmptyState title="Brak zadań" description="Nie ma zadań w tym widoku." headingLevel="h2" />
      )}
      {rows.length > 0 && (
        <>
          <h2 className="sr-only">Zadania</h2>
          {isDesktop ? (
            <TaskTable rows={rows} startingId={startingId} onStart={(task) => startTask(task)} />
          ) : (
            <ul aria-label="Lista zadań" className="flex flex-col gap-3">
              {rows.map((task) => (
                <TaskRow
                  key={task.id}
                  task={task}
                  starting={startingId === task.id}
                  onStart={() => startTask(task)}
                />
              ))}
            </ul>
          )}
        </>
      )}
    </div>
  )
}

function ProgressBar({ done, total }: { done: number; total: number }) {
  const percent = total > 0 ? Math.round((done / total) * 100) : 0
  return (
    <div
      role="progressbar"
      aria-label="Postęp zmiany"
      aria-valuemin={0}
      aria-valuemax={total}
      aria-valuenow={done}
      aria-valuetext={`${done} z ${total} wykonanych`}
      className="h-2 w-full overflow-hidden rounded-full bg-white/20"
    >
      <div className="bg-accent h-full rounded-full" style={{ width: `${percent}%` }} />
    </div>
  )
}

/** Desktop list: one row per task with typ, pojazd, priorytet, odległość, status and the action. */
function TaskTable({
  rows,
  startingId,
  onStart,
}: {
  rows: ServiceTask[]
  startingId: number | null
  onStart: (task: ServiceTask) => void
}) {
  const head = 'text-label text-muted px-4 py-3 text-left font-semibold'
  return (
    <div className="rounded-card border-line overflow-hidden border bg-white">
      <table aria-label="Lista zadań" className="text-body-ui w-full border-collapse">
        <thead className="bg-surface">
          <tr>
            <th scope="col" className={head}>
              Typ
            </th>
            <th scope="col" className={head}>
              Pojazd
            </th>
            <th scope="col" className={head}>
              Priorytet
            </th>
            <th scope="col" className={head}>
              Odległość
            </th>
            <th scope="col" className={head}>
              Status
            </th>
            <th scope="col" className={`${head} text-right`}>
              <span className="sr-only">Akcja</span>
            </th>
          </tr>
        </thead>
        <tbody>
          {rows.map((task) => {
            const Icon = TASK_TYPE_ICON[task.typ]
            const title = taskTitle(task)
            const badge = STATUS_BADGE[task.status]
            return (
              <tr key={task.id} className="border-line border-t">
                <td className="px-4 py-3">
                  <span className="flex items-center gap-3">
                    <span
                      aria-hidden
                      className={`flex size-9 shrink-0 items-center justify-center rounded-full ${PRIORITY_ICON_TONE[task.priorytet]}`}
                    >
                      <Icon size={18} />
                    </span>
                    <span className="text-ui text-ink">{title}</span>
                  </span>
                </td>
                <td className="text-ink px-4 py-3">{taskSubtitle(task) ?? '—'}</td>
                <td className="px-4 py-3">
                  <PriorityBadge priority={task.priorytet} />
                </td>
                <td className="text-muted px-4 py-3 whitespace-nowrap">
                  {formatDistance(task.odleglosc) ?? '—'}
                </td>
                <td className="px-4 py-3">
                  <Badge tone={badge.tone}>{badge.label}</Badge>
                </td>
                <td className="px-4 py-3 text-right">
                  {isOpenTask(task) && (
                    <Button
                      variant="outline"
                      size="sm"
                      aria-label={`Rozpocznij: ${title}`}
                      loading={startingId === task.id}
                      onClick={() => onStart(task)}
                    >
                      Rozpocznij
                    </Button>
                  )}
                </td>
              </tr>
            )
          })}
        </tbody>
      </table>
    </div>
  )
}
