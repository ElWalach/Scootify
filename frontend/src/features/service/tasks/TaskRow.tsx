import { ChevronRight } from 'lucide-react'
import { Badge, Button, PriorityBadge } from '../../../components/ui'
import type { Priority } from '../../../components/ui'
import type { ServiceTask } from '../../../api/service/tasks'
import { formatDistance, isOpenTask, taskSubtitle, taskTitle, TASK_TYPE_ICON } from './display'

/** Icon circle tint per priority, as in the task list design. */
export const PRIORITY_ICON_TONE: Record<Priority, string> = {
  pilne: 'bg-danger-bg text-brand',
  wysoki: 'bg-warning-bg text-warning-fg',
  sredni: 'bg-surface text-ink',
  niski: 'bg-surface text-muted',
}

/** One task as a card (phone list, and the prioritised list on the desktop map panel). */
export function TaskRow({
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
