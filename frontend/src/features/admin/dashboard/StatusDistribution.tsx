import clsx from 'clsx'
import {
  formatCount,
  segmentWidths,
  STATUS_LEGEND_LABEL,
  STATUS_SEGMENT_CLASS,
  STATUS_TEXT_CLASS,
} from './format'
import type { AdminDashboard } from '../../../api/admin/dashboard'

type Props = { distribution: AdminDashboard['rozkladStatusow'] }

/** "Statusy floty": one stacked bar (plain CSS, no chart library) with a legend of the counts. */
export function StatusDistribution({ distribution }: Props) {
  const segments = segmentWidths(distribution)
  const summary = segments
    .map(({ status, liczba }) => `${STATUS_LEGEND_LABEL[status]} ${formatCount(liczba)}`)
    .join(', ')

  return (
    <section
      aria-labelledby="status-heading"
      className="rounded-card border-line flex flex-col gap-4 border bg-white p-6"
    >
      <h2 id="status-heading" className="text-h3 text-ink">
        Statusy floty
      </h2>

      <div
        role="img"
        aria-label={`Rozkład statusów floty: ${summary}`}
        className="bg-surface flex h-3 overflow-hidden rounded-full"
      >
        {segments.map(({ status, percent }) => (
          <div
            key={status}
            data-testid={`status-segment-${status}`}
            className={clsx('h-full', STATUS_SEGMENT_CLASS[status])}
            style={{ width: `${percent}%` }}
          />
        ))}
      </div>

      <ul className="flex flex-col gap-2">
        {segments.map(({ status, liczba }) => (
          <li key={status} className="text-body-ui flex items-center justify-between gap-3">
            <span className="text-muted">{STATUS_LEGEND_LABEL[status]}</span>
            <span className={clsx('font-semibold', STATUS_TEXT_CLASS[status])}>
              {formatCount(liczba)}
            </span>
          </li>
        ))}
      </ul>
    </section>
  )
}
