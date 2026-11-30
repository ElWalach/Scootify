import { Bike, Clock, MapPin } from 'lucide-react'
import type { RideHistoryItem } from '../../../api/rideHistory'
import { Badge } from '../../../components/ui'
import { formatKm } from '../../../lib/format'
import { formatAmount, formatMinutes, formatRideTime, formatRoute } from './utils'

/** One finished ride: time, route, duration, distance, total amount and a penalty badge when charged. */
export function RideCard({ ride }: { ride: RideHistoryItem }) {
  const total = ride.koszt + ride.oplataDodatkowa
  return (
    <li className="rounded-card border-line flex flex-col gap-3 border bg-white p-4">
      <div className="flex items-start gap-3">
        <span
          aria-hidden
          className="bg-surface text-brand flex size-10 shrink-0 items-center justify-center rounded-full"
        >
          <Bike size={20} />
        </span>
        <div className="min-w-0 flex-1">
          <time dateTime={ride.rozpoczecie} className="text-ui text-ink block">
            {formatRideTime(ride.rozpoczecie)}
          </time>
          <p className="text-body-ui text-ink truncate">{formatRoute(ride.skad, ride.dokad)}</p>
        </div>
        <p className="text-ui text-ink shrink-0 whitespace-nowrap">{formatAmount(total)}</p>
      </div>
      <div className="text-label text-muted flex flex-wrap items-center gap-x-4 gap-y-2">
        <span className="flex items-center gap-1">
          <Clock aria-hidden size={14} />
          {formatMinutes(ride.czasSek)}
        </span>
        <span className="flex items-center gap-1">
          <MapPin aria-hidden size={14} />
          {formatKm(ride.dystansKm)}
        </span>
        {ride.oplataDodatkowa > 0 && (
          <Badge tone="danger" dot={false}>
            Kara {formatAmount(ride.oplataDodatkowa)}
          </Badge>
        )}
      </div>
    </li>
  )
}
