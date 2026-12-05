import { TriangleAlert } from 'lucide-react'
import { Link, useParams } from 'react-router-dom'
import { useRideSummary } from '../../api/rides'
import { Button, EmptyState } from '../../components/ui'
import { formatDuration, formatKm, formatPLN } from '../../lib/format'
import { settlementRows } from './ride/utils'

/** `/app/przejazd/:id/podsumowanie` – the settlement of a ride that ended in this session (spec K-1). */
export default function RideSummaryPage() {
  const { id } = useParams()
  const rideId = Number(id)
  const summary = useRideSummary(Number.isInteger(rideId) ? rideId : undefined)

  if (!summary.data) {
    return (
      <div className="flex flex-col gap-6 px-5 pt-6 pb-8 lg:mx-auto lg:w-full lg:max-w-5xl lg:px-8 lg:pt-8">
        <h1 className="text-h2 text-brand">Podsumowanie przejazdu</h1>
        <EmptyState
          title="Nie mamy szczegółów tego przejazdu"
          description="Podsumowanie pokazujemy zaraz po zakończeniu przejazdu. Znajdziesz je w historii przejazdów."
          headingLevel="h2"
          action={
            <Button as={Link} to="/app/przejazdy" variant="outline">
              Historia przejazdów
            </Button>
          }
        />
      </div>
    )
  }

  const { przejazd, rozliczenie, saldoPo, pozaStrefa } = summary.data
  const rows = settlementRows(rozliczenie)

  return (
    <div className="flex flex-col gap-6 px-5 pt-6 pb-8 lg:mx-auto lg:w-full lg:max-w-5xl lg:px-8 lg:pt-8">
      <h1 className="text-h2 text-brand">Podsumowanie przejazdu</h1>

      <section
        aria-label="Koszt przejazdu"
        className="rounded-card border-line flex flex-col gap-2 border p-5"
      >
        <p className="text-body-ui text-muted">Koszt przejazdu</p>
        <p className="text-h2 text-ink">{formatPLN(rozliczenie.razem)}</p>
        <p className="text-body-ui text-muted">
          {formatDuration(przejazd.czasSek)} · {formatKm(przejazd.dystansKm)}
        </p>
      </section>

      {pozaStrefa && (
        <p
          role="status"
          className="rounded-card bg-warning-bg text-warning-fg text-body-ui flex items-start gap-3 p-4"
        >
          <TriangleAlert aria-hidden size={18} className="mt-0.5 shrink-0" />
          <span>
            Przejazd zakończono poza strefą parkowania. Naliczono opłatę dodatkową{' '}
            {formatPLN(rozliczenie.oplataDodatkowa)}.
          </span>
        </p>
      )}

      {przejazd.status === 'nieoplacony' && (
        <div
          role="status"
          className="rounded-card bg-danger-bg text-danger-fg text-body-ui flex flex-col items-start gap-3 p-4"
        >
          <p>
            Saldo jest za niskie, dlatego przejazd został zapisany jako nieopłacony. Doładuj
            portfel, aby go uregulować.
          </p>
          <Button as={Link} to="/app/portfel" variant="outline" size="sm">
            Doładuj portfel
          </Button>
        </div>
      )}

      <dl className="flex flex-col gap-3">
        {rows.map((row) => (
          <div key={row.key} className="flex items-start justify-between gap-4">
            <div className="flex flex-col">
              <dt
                className={
                  row.tone === 'warning' ? 'text-body-ui text-warning-fg' : 'text-body-ui text-ink'
                }
              >
                {row.label}
              </dt>
              {row.hint && <dd className="text-label text-muted">{row.hint}</dd>}
            </div>
            <dd
              className={
                row.tone === 'warning'
                  ? 'text-body-ui text-warning-fg font-semibold'
                  : 'text-body-ui text-ink font-semibold'
              }
            >
              {row.value}
            </dd>
          </div>
        ))}
        <div className="border-line flex items-center justify-between border-t pt-3">
          <dt className="text-ui text-ink">Razem</dt>
          <dd className="text-data text-ink">{formatPLN(rozliczenie.razem)}</dd>
        </div>
      </dl>

      <p className="text-body-ui text-muted">
        Saldo po przejeździe: <span className="text-ink font-semibold">{formatPLN(saldoPo)}</span>
      </p>

      <Button as={Link} to="/app" fullWidth>
        Wróć do mapy
      </Button>
    </div>
  )
}
