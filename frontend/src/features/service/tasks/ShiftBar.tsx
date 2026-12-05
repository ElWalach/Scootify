import { Truck } from 'lucide-react'
import clsx from 'clsx'
import type { ServiceSummary } from '../../../api/service/tasks'

/**
 * Shift and van of the serwisant. `bar`: the phone strip over the operations map. `sidebar`: the top of the dark
 * desktop navigation (stacked, no card).
 */
export function ShiftBar({
  summary,
  variant = 'bar',
}: {
  summary: ServiceSummary
  variant?: 'bar' | 'sidebar'
}) {
  const { od, do: until, van } = summary.zmiana
  const sidebar = variant === 'sidebar'
  return (
    <div
      className={clsx(
        'text-white',
        sidebar
          ? 'rounded-btn flex flex-col items-start gap-2 bg-white/10 p-3'
          : 'bg-ink rounded-card flex items-center justify-between gap-3 px-4 py-3 shadow-md',
      )}
    >
      <span className="text-ui flex items-center gap-2.5">
        <span aria-hidden className="bg-success-fg size-2.5 rounded-full" />
        {`Zmiana ${od}–${until}`}
      </span>
      <span className="text-ui text-accent flex items-center gap-2">
        <Truck aria-hidden size={18} />
        {van}
      </span>
    </div>
  )
}
