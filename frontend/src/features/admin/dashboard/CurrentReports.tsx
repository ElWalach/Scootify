import { TriangleAlert } from 'lucide-react'
import { Link } from 'react-router-dom'
import type { DashboardReport } from '../../../api/admin/dashboard'
import { EmptyState, PriorityBadge } from '../../../components/ui'
import { CATEGORY_LABEL, formatTimeAgo } from './format'

type Props = { reports: DashboardReport[]; now: Date }

/** "Bieżące zgłoszenia": the most urgent unresolved fault reports, linking to the reports board. */
export function CurrentReports({ reports, now }: Props) {
  return (
    <section
      aria-labelledby="reports-heading"
      className="rounded-card border-line flex flex-col gap-4 border bg-white p-6"
    >
      <div className="flex items-center justify-between gap-3">
        <h2 id="reports-heading" className="text-h3 text-ink">
          Bieżące zgłoszenia
        </h2>
        <Link
          to="/admin/zgloszenia"
          className="text-body-ui text-brand shrink-0 font-semibold whitespace-nowrap hover:underline"
        >
          Wszystkie →
        </Link>
      </div>

      {reports.length === 0 ? (
        <EmptyState
          title="Brak bieżących zgłoszeń"
          description="Wszystkie zgłoszenia są rozwiązane."
        />
      ) : (
        <ul className="divide-line flex flex-col divide-y">
          {reports.map((report) => (
            <li key={report.id}>
              <Link
                to={`/admin/zgloszenia?zgloszenie=${report.id}`}
                className="rounded-btn hover:bg-surface focus-visible:outline-accent flex items-center gap-3 py-3"
              >
                <span
                  aria-hidden
                  className="bg-surface text-brand flex size-9 shrink-0 items-center justify-center rounded-full"
                >
                  <TriangleAlert size={17} />
                </span>
                <span className="flex min-w-0 flex-1 flex-col">
                  <span className="text-body-ui text-ink truncate font-semibold">
                    {report.hulajnoga.kodQr} · {CATEGORY_LABEL[report.kategoria]}
                  </span>
                  <span className="text-label text-muted">
                    {formatTimeAgo(report.utworzono, now)}
                  </span>
                </span>
                <PriorityBadge priority={report.priorytet} />
              </Link>
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
