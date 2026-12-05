import { Plus, Search } from 'lucide-react'
import { useState } from 'react'
import type { AdminReport } from '../../api/admin/reports'
import { useReports, useServiceStaff, useUpdateReport } from '../../api/admin/reports'
import { Badge, Button, ErrorState, SelectField, Spinner } from '../../components/ui'
import type { Priority, ReportStatus } from '../../components/ui'
import { PRIORITY } from '../../components/ui/Badge'
import { CreateTaskModal } from './reports/CreateTaskModal'
import { COLUMNS, errorMessage, matchesFilter } from './reports/board'
import { ReportCard } from './reports/ReportCard'
import { ReportDetailsModal } from './reports/ReportDetailsModal'

/** `/admin/zgloszenia` – fault reports as a 4-column board (spec A-2). Moves are buttons, not drag & drop. */
export default function ReportsBoardPage() {
  const [search, setSearch] = useState('')
  const [priority, setPriority] = useState('')
  const [openId, setOpenId] = useState<number | null>(null)
  const [creating, setCreating] = useState(false)
  const update = useUpdateReport()
  // Warms the staff cache that the optimistic assignment reads its name from.
  useServiceStaff()

  const filtering = search.trim() !== '' || priority !== ''
  const busyId = update.isPending ? (update.variables?.id ?? null) : null

  return (
    <div className="flex flex-col gap-6">
      <header className="flex flex-wrap items-end justify-between gap-4">
        <div className="flex flex-col gap-1">
          <h1 className="text-h2 text-brand">Zgłoszenia i serwis</h1>
          <p className="text-body-ui text-muted">Awarie zgłoszone przez klientów i serwisantów</p>
        </div>
        <Button onClick={() => setCreating(true)}>
          <Plus aria-hidden size={18} />
          Nowe zlecenie
        </Button>
      </header>

      <div className="flex flex-wrap items-end gap-3">
        <div className="relative">
          <Search
            aria-hidden
            size={18}
            className="text-muted absolute top-1/2 left-3 -translate-y-1/2"
          />
          <input
            type="search"
            aria-label="Szukaj zgłoszeń"
            placeholder="Szukaj…"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            className="rounded-btn border-line text-body-ui text-ink placeholder:text-muted focus-visible:border-brand h-11 w-64 border bg-white pr-3 pl-10"
          />
        </div>
        <div className="w-44">
          <SelectField
            label="Priorytet"
            value={priority}
            onChange={(e) => setPriority(e.target.value)}
          >
            <option value="">Wszystkie</option>
            {(Object.keys(PRIORITY) as Priority[]).map((p) => (
              <option key={p} value={p}>
                {PRIORITY[p].label}
              </option>
            ))}
          </SelectField>
        </div>
      </div>

      {update.isError && openId === null && (
        <p role="alert" className="rounded-btn bg-danger-bg text-danger-fg text-body-ui px-4 py-3">
          {errorMessage(update.error)}
        </p>
      )}

      <div className="flex gap-4 overflow-x-auto pb-2">
        {COLUMNS.map((column) => (
          <BoardColumn
            key={column.status}
            status={column.status}
            label={column.label}
            filter={(r) => matchesFilter(r, search, priority)}
            filtering={filtering}
            busyId={busyId}
            onOpen={setOpenId}
            onMove={(report, next) => update.mutate({ id: report.id, body: { status: next } })}
          />
        ))}
      </div>

      <ReportDetailsModal reportId={openId} onClose={() => setOpenId(null)} />
      <CreateTaskModal open={creating} onClose={() => setCreating(false)} />
    </div>
  )
}

type BoardColumnProps = {
  status: ReportStatus
  label: string
  filter: (report: AdminReport) => boolean
  filtering: boolean
  busyId: number | null
  onOpen: (id: number) => void
  onMove: (report: AdminReport, next: ReportStatus) => void
}

/** One status column: its count (the server's `razem`, or the filtered count while filtering) and its cards. */
function BoardColumn({
  status,
  label,
  filter,
  filtering,
  busyId,
  onOpen,
  onMove,
}: BoardColumnProps) {
  const query = useReports(status)
  const loaded = query.data?.elementy ?? []
  const items = loaded.filter(filter)
  const count = filtering ? items.length : query.data?.razem
  const headingId = `column-${status}`

  return (
    <section
      aria-labelledby={headingId}
      className="bg-surface rounded-card flex w-[270px] shrink-0 flex-col gap-3 p-3"
    >
      <h2 id={headingId} className="text-ui text-ink flex items-center gap-2 px-1 py-1">
        {label}
        {count !== undefined && <Badge>{count}</Badge>}
      </h2>

      {query.isPending && (
        <div className="flex justify-center py-8">
          <Spinner size={24} />
        </div>
      )}
      {query.isError && (
        <ErrorState message="Nie udało się pobrać zgłoszeń." onRetry={() => query.refetch()} />
      )}
      {query.data && items.length === 0 && (
        <p className="text-label text-muted px-2 py-6 text-center">Brak zgłoszeń</p>
      )}
      {items.length > 0 && (
        <ul className="flex flex-col gap-3">
          {items.map((report) => (
            <li key={report.id}>
              <ReportCard
                report={report}
                busy={busyId === report.id}
                onOpen={() => onOpen(report.id)}
                onMove={(next) => onMove(report, next)}
              />
            </li>
          ))}
        </ul>
      )}
      {query.data && query.data.razem > loaded.length && (
        <p className="text-label text-muted px-1">
          Pokazano {loaded.length} z {query.data.razem}, najnowsze.
        </p>
      )}
    </section>
  )
}
