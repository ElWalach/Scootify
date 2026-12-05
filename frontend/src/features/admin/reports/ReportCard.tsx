import type { AdminReport } from '../../../api/admin/reports'
import { Button, Card, PriorityBadge } from '../../../components/ui'
import type { ReportStatus } from '../../../components/ui'
import { categoryLabel } from '../../client/reports/categories'
import { QUICK_ACTIONS, formatAge, initials } from './board'

type ReportCardProps = {
  report: AdminReport
  /** This card's move is in flight. */
  busy: boolean
  onOpen: () => void
  onMove: (next: ReportStatus) => void
}

/** One report on the board: code, category, priority, age, reporter, assignee and the one-click move. */
export function ReportCard({ report, busy, onOpen, onMove }: ReportCardProps) {
  const { kodQr } = report.hulajnoga
  const quick = QUICK_ACTIONS[report.status]
  return (
    <Card className="flex flex-col gap-3 p-4">
      <div className="flex items-start justify-between gap-2">
        <span className="text-label text-muted font-semibold">{kodQr}</span>
        <PriorityBadge priority={report.priorytet} />
      </div>
      <h3 className="text-ui text-ink">{categoryLabel(report.kategoria)}</h3>
      <p className="text-label text-muted">
        {report.zglaszajacy.imieNazwisko} · {formatAge(report.utworzono)}
      </p>
      {report.przypisany ? (
        <p className="text-body-ui text-ink flex items-center gap-2">
          <span
            aria-hidden
            className="bg-info-bg text-info-fg text-label flex size-8 items-center justify-center rounded-full font-semibold"
          >
            {initials(report.przypisany.imieNazwisko)}
          </span>
          {report.przypisany.imieNazwisko}
        </p>
      ) : (
        <p>
          <Button
            variant="ghost"
            size="sm"
            className="text-brand -ml-3 font-semibold"
            onClick={onOpen}
          >
            + Przypisz serwisanta
          </Button>
        </p>
      )}
      <div className="flex flex-wrap items-center justify-between gap-2">
        {quick ? (
          <Button
            variant="outline"
            size="sm"
            loading={busy}
            aria-label={`${quick.label} ${kodQr}`}
            onClick={() => onMove(quick.next)}
          >
            {quick.label}
          </Button>
        ) : (
          <span />
        )}
        <Button variant="ghost" size="sm" aria-label={`Szczegóły ${kodQr}`} onClick={onOpen}>
          Szczegóły
        </Button>
      </div>
    </Card>
  )
}
