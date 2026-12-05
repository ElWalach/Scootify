import { useState } from 'react'
import { useAdminScooters } from '../../../api/admin/dashboard'
import { ScooterMap } from '../../../components/map'
import { Chip, ErrorState, Spinner } from '../../../components/ui'
import { FLEET_FILTER_LABEL, matchesFleetFilter } from './format'
import type { FleetFilter } from './format'

const FILTERS: FleetFilter[] = ['all', 'faults', 'lowBattery']

/** "Mapa floty — na żywo": all scooters on a map, refreshed every 10 s, with three quick filters. */
export function FleetMap() {
  const [filter, setFilter] = useState<FleetFilter>('all')
  const fleet = useAdminScooters()
  const scooters = fleet.data?.elementy ?? []
  const visible = scooters.filter((scooter) => matchesFleetFilter(scooter, filter))

  return (
    <section
      aria-labelledby="fleet-map-heading"
      className="rounded-card border-line flex flex-col gap-4 border bg-white p-6"
    >
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h2 id="fleet-map-heading" className="text-h3 text-ink">
          Mapa floty — na żywo
        </h2>
        <div role="group" aria-label="Filtr hulajnóg na mapie" className="flex flex-wrap gap-2">
          {FILTERS.map((option) => (
            <Chip key={option} pressed={filter === option} onClick={() => setFilter(option)}>
              {FLEET_FILTER_LABEL[option]}
            </Chip>
          ))}
        </div>
      </div>

      {fleet.isPending && (
        <div className="flex h-80 items-center justify-center lg:h-[501px]">
          <Spinner size={32} />
        </div>
      )}
      {fleet.isError && !fleet.data && (
        <ErrorState
          title="Nie udało się wczytać mapy"
          message="Nie udało się pobrać hulajnóg. Spróbuj ponownie."
          onRetry={() => fleet.refetch()}
        />
      )}
      {fleet.data && (
        <>
          <ScooterMap scooters={visible} className="rounded-map h-80 lg:h-[501px]" />
          {visible.length === 0 && (
            <p className="text-body-ui text-muted text-center">
              Brak hulajnóg dla wybranego filtra.
            </p>
          )}
        </>
      )}
    </section>
  )
}
