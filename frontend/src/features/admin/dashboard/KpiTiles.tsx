import { Battery, Bike, Check, Wallet, Wrench } from 'lucide-react'
import type { ReactNode } from 'react'
import type { AdminDashboard } from '../../../api/admin/dashboard'
import { StatTile } from '../../../components/ui'
import type { BadgeTone } from '../../../components/ui'
import { formatCount, formatRevenue, revenueDelta, shareOfFleet } from './format'

type Props = {
  kpi: AdminDashboard['kpi']
  /** Total scooters across all statuses, for the "% floty" deltas. */
  fleetTotal: number
}

type Tile = {
  label: string
  value: string
  icon: ReactNode
  delta?: { text: string; tone?: BadgeTone }
}

/** The five KPI tiles of the dashboard (spec A-1). Deltas are derived from the same response. */
export function KpiTiles({ kpi, fleetTotal }: Props) {
  const revenue = revenueDelta(kpi.przychodDzis, kpi.przychodWczoraj)
  const tiles: Tile[] = [
    {
      label: 'W użyciu',
      value: formatCount(kpi.wUzyciu),
      icon: <Bike size={16} />,
      delta:
        fleetTotal > 0
          ? { text: `${shareOfFleet(kpi.wUzyciu, fleetTotal)}% floty`, tone: 'info' }
          : undefined,
    },
    {
      label: 'Dostępne',
      value: formatCount(kpi.dostepne),
      icon: <Check size={16} />,
      delta:
        fleetTotal > 0
          ? { text: `${shareOfFleet(kpi.dostepne, fleetTotal)}% floty`, tone: 'success' }
          : undefined,
    },
    {
      label: 'W serwisie',
      value: formatCount(kpi.wSerwisie),
      icon: <Wrench size={16} />,
      delta: {
        text: `${formatCount(kpi.noweZgloszeniaDzis)} nowych dziś`,
        tone: kpi.noweZgloszeniaDzis > 0 ? 'danger' : 'neutral',
      },
    },
    {
      label: 'Do naładowania',
      value: formatCount(kpi.doNaladowania),
      icon: <Battery size={16} />,
      delta: { text: `${formatCount(kpi.krytyczneBaterie)} krytyczne`, tone: 'warning' },
    },
    {
      label: 'Przychód dziś',
      value: formatRevenue(kpi.przychodDzis),
      icon: <Wallet size={16} />,
      delta: revenue,
    },
  ]

  return (
    <section
      aria-label="Wskaźniki"
      className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-5"
    >
      {tiles.map((tile) => (
        <StatTile
          key={tile.label}
          label={tile.label}
          value={tile.value}
          icon={tile.icon}
          delta={tile.delta}
        />
      ))}
    </section>
  )
}
