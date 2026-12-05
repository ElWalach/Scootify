import { ChevronRight } from 'lucide-react'
import { Link, useLocation } from 'react-router-dom'
import { useMe } from '../../api/auth'
import { useStaffReports } from '../../api/service/repairs'
import type { StaffReport } from '../../api/service/repairs'
import {
  EmptyState,
  ErrorState,
  PriorityBadge,
  ReportStatusBadge,
  Spinner,
} from '../../components/ui'
import { formatDateTime } from '../../lib/format'
import { categoryLabel } from '../client/reports/categories'
import { groupReports, REPAIR_GROUPS, reportNumber } from './repairs/display'

/** Listing size per query: the groups are shown in full (no pagination yet). */
const LIST_SIZE = 100

/** Serwis · Naprawy: my reports to handle and the new unassigned ones, grouped by status. */
export default function RepairsPage() {
  const location = useLocation()
  const notice = (location.state as { notice?: string } | null)?.notice
  const me = useMe()
  const meId = me.data?.id

  const mine = useStaffReports({ przypisany: meId, liczba: LIST_SIZE }, meId !== undefined)
  const unassigned = useStaffReports({ status: 'nowe', liczba: LIST_SIZE })

  const pending = me.isPending || mine.isPending || unassigned.isPending
  const failed = !pending && (mine.isError || unassigned.isError)
  const reports: StaffReport[] = [
    ...(unassigned.data?.elementy ?? []),
    ...(mine.data?.elementy ?? []),
  ]

  return (
    <div className="bg-surface flex min-h-[calc(100dvh-4rem)] flex-col gap-5 px-5 pt-8 pb-8 lg:mx-auto lg:min-h-dvh lg:max-w-6xl lg:px-8 lg:pt-8">
      <h1 className="text-h2 text-brand">Naprawy</h1>

      {notice && (
        <p role="status" className="text-body-ui text-success-fg">
          {notice}
        </p>
      )}

      {pending && (
        <div className="flex justify-center py-12">
          <Spinner size={32} />
        </div>
      )}
      {failed && (
        <ErrorState
          title="Nie udało się pobrać napraw"
          message="Nie udało się pobrać listy zgłoszeń. Spróbuj ponownie."
          onRetry={() => {
            void mine.refetch()
            void unassigned.refetch()
          }}
        />
      )}
      {!pending && !failed && reports.length === 0 && (
        <EmptyState title="Brak napraw" description="Nie ma zgłoszeń do obsługi." />
      )}

      {!pending &&
        !failed &&
        REPAIR_GROUPS.map((group) => {
          const rows = groupReports(reports, group.status)
          if (rows.length === 0) return null
          return (
            <section key={group.status} aria-labelledby={`repairs-${group.status}`}>
              <h2 id={`repairs-${group.status}`} className="text-ui text-ink mb-3">
                {group.label} <span className="text-muted">({rows.length})</span>
              </h2>
              <ul aria-label={group.label} className="flex flex-col gap-3">
                {rows.map((report) => (
                  <RepairRow key={report.id} report={report} />
                ))}
              </ul>
            </section>
          )
        })}
    </div>
  )
}

function RepairRow({ report }: { report: StaffReport }) {
  const title = categoryLabel(report.kategoria)
  return (
    <li>
      <Link
        to={`/serwis/naprawy/${report.id}`}
        aria-label={`${title}, ${reportNumber(report.id)}, ${report.hulajnoga.kodQr}`}
        className="rounded-card border-line focus-visible:outline-brand flex items-center gap-4 border bg-white p-4"
      >
        <div className="flex min-w-0 flex-1 flex-col gap-1">
          <div className="flex flex-wrap items-center gap-2">
            <PriorityBadge priority={report.priorytet} />
            <ReportStatusBadge status={report.status} />
          </div>
          <h3 className="text-ui text-ink truncate">{title}</h3>
          <p className="text-body-ui text-muted truncate">
            {`${reportNumber(report.id)} · ${report.hulajnoga.kodQr} · ${formatDateTime(report.utworzono)}`}
          </p>
        </div>
        <ChevronRight aria-hidden size={20} className="text-muted shrink-0" />
      </Link>
    </li>
  )
}
