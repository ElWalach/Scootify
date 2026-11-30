import type { RideHistorySummary } from '../../../api/rideHistory'
import { formatKm } from '../../../lib/format'
import { formatAmount } from './utils'

/** Three tiles for the whole selected period: rides, distance and money spent. */
export function SummaryTiles({ summary }: { summary: RideHistorySummary }) {
  return (
    <dl aria-label="Podsumowanie okresu" className="grid grid-cols-3 gap-3">
      <SummaryTile label="przejazdy" value={String(summary.liczba)} testId="stat-liczba" />
      <SummaryTile label="dystans" value={formatKm(summary.km)} testId="stat-km" />
      <SummaryTile label="wydane" value={formatAmount(summary.kwota)} testId="stat-kwota" />
    </dl>
  )
}

function SummaryTile({ label, value, testId }: { label: string; value: string; testId: string }) {
  return (
    <div className="rounded-card border-line flex min-w-0 flex-col-reverse gap-1 border bg-white p-3">
      <dt className="text-label text-muted">{label}</dt>
      <dd data-testid={testId} className="text-data text-ink truncate">
        {value}
      </dd>
    </div>
  )
}
