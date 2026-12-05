import { BatteryLow, MapPin, TriangleAlert, Truck } from 'lucide-react'
import type { LucideIcon } from 'lucide-react'
import { useState } from 'react'
import { useServiceMap, useServiceSummary, useServiceTasks } from '../../api/service/tasks'
import type { ServiceSummary, ServiceTask } from '../../api/service/tasks'
import { ScooterMap } from '../../components/map'
import {
  BottomSheet,
  Button,
  Chip,
  EmptyState,
  ErrorState,
  PriorityBadge,
  Spinner,
} from '../../components/ui'
import {
  MAP_FILTER_LABEL,
  MAP_FILTER_ORDER,
  TASK_TYPE_ICON,
  formatDistance,
  mapsDirectionsUrl,
  matchesMapFilter,
  servicePinVariant,
  taskPoint,
  taskSubtitle,
  taskTitle,
} from './tasks/display'
import type { MapFilter } from './tasks/display'
import { useServiceLocation, useStartServiceTask } from './tasks/hooks'

const FILTER_ICON: Record<MapFilter, LucideIcon> = {
  bateria: BatteryLow,
  usterki: TriangleAlert,
  pozaStrefa: MapPin,
  relokacja: Truck,
}

/** Counter shown in each chip: the open tasks of that kind from `GET /api/service/summary`. */
const FILTER_COUNT: Record<MapFilter, keyof ServiceSummary['liczniki']> = {
  bateria: 'bateria',
  usterki: 'usterki',
  pozaStrefa: 'pozaStrefa',
  relokacja: 'relokacja',
}

/** Serwis-01 · Mapa operacyjna: scooters needing intervention (polled), filter chips, shift bar and the next task. */
export default function OpsMapPage() {
  // The first chip starts active (design service-01); deselecting every chip shows all scooters again.
  const [filters, setFilters] = useState<MapFilter[]>([MAP_FILTER_ORDER[0]])
  const location = useServiceLocation()
  const summary = useServiceSummary()
  const map = useServiceMap()
  const nearest = useServiceTasks({ lat: location.lat, lng: location.lng, liczba: 1 })
  const { startTask, startingId, error, notice } = useStartServiceTask()

  const scooters = map.data?.hulajnogi ?? []
  const visible =
    filters.length === 0
      ? scooters
      : scooters.filter((scooter) => filters.some((filter) => matchesMapFilter(scooter, filter)))

  const toggle = (filter: MapFilter) =>
    setFilters((current) =>
      current.includes(filter) ? current.filter((f) => f !== filter) : [...current, filter],
    )

  const task = nearest.data?.elementy[0]

  return (
    <div className="relative h-[calc(100dvh-4rem)] min-h-[32rem] overflow-hidden">
      <h1 className="sr-only">Mapa operacyjna</h1>

      {map.data && (
        <ScooterMap
          scooters={visible}
          zones={map.data.strefy}
          center={location}
          pinVariant={servicePinVariant}
          fill
          // The shift bar and filter chips cover the top-right corner where Leaflet puts its zoom buttons.
          zoomControl={false}
        />
      )}
      {map.isPending && (
        <div className="bg-map flex h-full items-center justify-center">
          <Spinner size={32} />
        </div>
      )}

      <div className="absolute inset-x-5 top-5 z-[1000] flex flex-col gap-3">
        {summary.data && <ShiftBar summary={summary.data} />}

        <div role="group" aria-label="Filtr mapy" className="flex flex-wrap gap-2">
          {MAP_FILTER_ORDER.map((filter) => {
            const Icon = FILTER_ICON[filter]
            const count = summary.data?.liczniki[FILTER_COUNT[filter]]
            return (
              <Chip
                key={filter}
                pressed={filters.includes(filter)}
                onClick={() => toggle(filter)}
                className="shadow-md"
              >
                <Icon aria-hidden size={16} />
                {count === undefined
                  ? MAP_FILTER_LABEL[filter]
                  : `${MAP_FILTER_LABEL[filter]} (${count})`}
              </Chip>
            )
          })}
        </div>

        {map.isError && !map.data && (
          <div className="rounded-card bg-white p-3 shadow-md">
            <ErrorState
              title="Nie udało się wczytać mapy"
              message="Nie udało się pobrać hulajnóg. Spróbuj ponownie."
              onRetry={() => map.refetch()}
            />
          </div>
        )}
        {map.data && filters.length > 0 && visible.length === 0 && (
          <p role="status" className="text-body-ui text-ink rounded-card bg-white p-3 shadow-md">
            Brak hulajnóg dla wybranego filtra.
          </p>
        )}
      </div>

      <BottomSheet label="Najbliższe zadanie">
        <div className="flex items-center justify-between gap-3">
          <h2 className="text-h3 text-ink">Najbliższe zadanie</h2>
          {task && <PriorityBadge priority={task.priorytet} />}
        </div>

        {nearest.isPending && (
          <div className="flex justify-center py-8">
            <Spinner size={28} />
          </div>
        )}
        {nearest.isError && !nearest.data && (
          <ErrorState
            title="Nie udało się pobrać zadań"
            message="Spróbuj ponownie za chwilę."
            onRetry={() => nearest.refetch()}
          />
        )}
        {nearest.data && !task && (
          <EmptyState
            title="Brak otwartych zadań"
            description="Na tę chwilę nie ma zadań do wykonania."
          />
        )}
        {task && (
          <NearestTask
            task={task}
            starting={startingId === task.id}
            onStart={() => startTask(task)}
          />
        )}

        {error && (
          <p role="alert" className="text-body-ui text-danger-fg mt-3">
            {error}
          </p>
        )}
        {notice && (
          <p role="status" className="text-body-ui text-success-fg mt-3">
            {notice}
          </p>
        )}
      </BottomSheet>
    </div>
  )
}

function ShiftBar({ summary }: { summary: ServiceSummary }) {
  const { od, do: until, van } = summary.zmiana
  return (
    <div className="bg-ink rounded-card flex items-center justify-between gap-3 px-4 py-3 text-white shadow-md">
      <span className="text-ui flex items-center gap-2.5">
        <span aria-hidden className="bg-success-fg size-2.5 rounded-full" />
        {`Zmiana ${od}–${until}`}
      </span>
      <span className="text-ui text-accent flex items-center gap-2">
        <Truck aria-hidden size={18} />
        {van}
      </span>
    </div>
  )
}

function NearestTask({
  task,
  starting,
  onStart,
}: {
  task: ServiceTask
  starting: boolean
  onStart: () => void
}) {
  const point = taskPoint(task)
  const TypeIcon = TASK_TYPE_ICON[task.typ]
  const meta = [taskSubtitle(task), formatDistance(task.odleglosc)].filter(Boolean).join(' · ')
  return (
    <>
      <div className="mt-4 flex items-center gap-3">
        <span
          aria-hidden
          className="bg-ink text-accent flex size-11 shrink-0 items-center justify-center rounded-full"
        >
          <TypeIcon size={20} />
        </span>
        <div className="min-w-0">
          <p className="text-ui text-ink truncate">{taskTitle(task)}</p>
          {meta && <p className="text-body-ui text-muted truncate">{meta}</p>}
        </div>
      </div>

      <div className="mt-4 grid grid-cols-2 gap-3">
        {point ? (
          <Button
            as="a"
            variant="dark"
            href={mapsDirectionsUrl(point)}
            target="_blank"
            rel="noopener noreferrer"
            fullWidth
          >
            Nawiguj
          </Button>
        ) : (
          <Button variant="dark" disabled fullWidth>
            Nawiguj
          </Button>
        )}
        <Button fullWidth loading={starting} onClick={onStart}>
          Rozpocznij
        </Button>
      </div>
    </>
  )
}
