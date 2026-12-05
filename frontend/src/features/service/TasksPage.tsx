import { ChevronRight } from 'lucide-react'
import { useState } from 'react'
import { useServiceSummary, useServiceTasks } from '../../api/service/tasks'
import type { ServiceTask, ServiceTasksQuery } from '../../api/service/tasks'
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
import type { Priority } from '../../components/ui'
import {
  formatDistance,
  isOpenTask,
  taskSubtitle,
  taskTitle,
  TASK_TYPE_ICON,
} from './tasks/display'
import { useServiceLocation, useStartServiceTask } from './tasks/hooks'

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

/** Icon circle tint per priority, as in the task list design. */
const PRIORITY_ICON_TONE: Record<Priority, string> = {
  pilne: 'bg-danger-bg text-brand',
  wysoki: 'bg-warning-bg text-warning-fg',
  sredni: 'bg-surface text-ink',
  niski: 'bg-surface text-muted',
}

/** Serwis-02 · Lista zadań: today's progress, tabs by status, type chips and the list sorted by priority and distance. */
export default function TasksPage() {
  const [status, setStatus] = useState<StatusTab>('otwarte')
  const [typ, setTyp] = useState<ServiceTasksQuery['typ']>(undefined)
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
    <div className="bg-surface flex min-h-[calc(100dvh-4rem)] flex-col gap-5 px-5 pt-8 pb-8">
      <h1 className="text-h2 text-brand">Zadania na dziś</h1>

      {summary.data && (
        <section
          aria-label="Postęp zmiany"
          className="bg-ink rounded-card flex flex-col gap-3 px-5 py-4 text-white"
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
          className="-mx-5 flex gap-2 overflow-x-auto px-5"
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

function TaskRow({
  task,
  starting,
  onStart,
}: {
  task: ServiceTask
  starting: boolean
  onStart: () => void
}) {
  const Icon = TASK_TYPE_ICON[task.typ]
  const title = taskTitle(task)
  const meta = taskSubtitle(task)
  const distance = formatDistance(task.odleglosc)
  const open = isOpenTask(task)

  return (
    <li className="rounded-card border-line flex items-center gap-4 border bg-white p-4">
      <span
        aria-hidden
        className={`flex size-10 shrink-0 items-center justify-center rounded-full ${PRIORITY_ICON_TONE[task.priorytet]}`}
      >
        <Icon size={20} />
      </span>

      <div className="flex min-w-0 flex-1 flex-col gap-1">
        <div className="flex flex-wrap items-center gap-2">
          <PriorityBadge priority={task.priorytet} />
          {task.status === 'w_toku' && <Badge tone="info">W toku</Badge>}
          {task.status === 'wykonane' && <Badge tone="success">Wykonane</Badge>}
          {distance && <span className="text-label text-muted">{distance}</span>}
        </div>
        <h3 className="text-ui text-ink truncate">{title}</h3>
        {meta && <p className="text-body-ui text-muted truncate">{meta}</p>}
      </div>

      {open && (
        <Button
          variant="ghost"
          size="sm"
          aria-label={`Rozpocznij: ${title}`}
          loading={starting}
          onClick={onStart}
          className="shrink-0 px-2"
        >
          {!starting && <ChevronRight aria-hidden size={20} className="text-muted" />}
        </Button>
      )}
    </li>
  )
}
