import { useState } from 'react'
import { useAdminScooterHistory } from '../../../api/admin/fleet'
import { Pagination, Spinner } from '../../../components/ui'
import { SCOOTER_STATUS } from '../../../components/ui/Badge'
import type { ScooterStatus } from '../../../components/ui'
import { formatDateTime } from '../../../lib/format'

const LIMIT = 5

/** "Historia statusów" – newest first, paged (`GET /api/admin/scooters/{id}/history`). */
export function StatusHistory({ scooterId }: { scooterId: number }) {
  const [strona, setStrona] = useState(1)
  const history = useAdminScooterHistory(scooterId, strona, LIMIT)
  const data = history.data
  const label = (status: ScooterStatus) => SCOOTER_STATUS[status].label

  return (
    <section
      aria-labelledby="history-heading"
      className="rounded-card border-line flex flex-col gap-3 border bg-white p-5"
    >
      <h2 id="history-heading" className="text-h3 text-ink">
        Historia statusów
      </h2>
      {history.isPending && <Spinner size={24} />}
      {history.isError && (
        <p className="text-body-ui text-danger-fg">Nie udało się pobrać historii.</p>
      )}
      {data && data.razem === 0 && <p className="text-body-ui text-muted">Brak wpisów.</p>}
      {data && data.elementy.length > 0 && (
        <ol className="divide-line flex flex-col divide-y">
          {data.elementy.map((entry) => (
            <li key={entry.id} className="flex flex-col gap-1 py-3">
              <span className="text-label text-muted">
                {formatDateTime(entry.zmieniono)} · {entry.zmienil?.login ?? 'nieznany autor'}
              </span>
              <span className="text-body-ui text-ink">
                {entry.zStatusu
                  ? `${label(entry.zStatusu)} → ${label(entry.naStatus)}`
                  : `Dodano: ${label(entry.naStatus)}`}
              </span>
              {entry.notatka && <span className="text-label text-muted">{entry.notatka}</span>}
            </li>
          ))}
        </ol>
      )}
      {data && (
        <div className="flex justify-end">
          <Pagination
            page={strona}
            pageCount={Math.ceil(data.razem / LIMIT)}
            onPageChange={setStrona}
          />
        </div>
      )}
    </section>
  )
}
