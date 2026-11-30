import clsx from 'clsx'
import { Check, Clock, Zap } from 'lucide-react'
import type { LucideIcon } from 'lucide-react'
import { UNLOCK_STEPS } from './utils'

/** Icon of each step while it is still pending (design client-03). */
const PENDING_ICONS: LucideIcon[] = [Check, Check, Zap, Clock]

type Props = {
  /** How many steps are finished (0 to 4). */
  completed: number
}

/** The four unlock steps. A visually hidden live region announces each finished step to screen readers. */
export function UnlockSteps({ completed }: Props) {
  const lastDone = completed > 0 ? UNLOCK_STEPS[completed - 1] : null
  return (
    <div className="flex flex-col gap-4">
      <ol className="flex flex-col gap-4">
        {UNLOCK_STEPS.map((label, index) => {
          const done = index < completed
          const Icon = done ? Check : PENDING_ICONS[index]
          return (
            <li key={label} className="flex items-center gap-3">
              <span
                aria-hidden
                className={clsx(
                  'flex size-7 shrink-0 items-center justify-center rounded-full',
                  done ? 'bg-success-bg text-success-fg' : 'bg-surface text-muted',
                )}
              >
                <Icon size={14} />
              </span>
              <span className={clsx('text-body-ui', done ? 'text-ink' : 'text-muted')}>
                {label}
              </span>
            </li>
          )
        })}
      </ol>
      <p aria-live="polite" className="sr-only">
        {lastDone ? `Zrobione: ${lastDone}` : ''}
      </p>
    </div>
  )
}
