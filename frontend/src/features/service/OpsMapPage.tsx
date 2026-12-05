import { BatteryLow, MapPin, TriangleAlert, Truck } from 'lucide-react'
import type { LucideIcon } from 'lucide-react'
import { useState } from 'react'
import { useServiceMap, useServiceSummary, useServiceTasks } from '../../api/service/tasks'
import type { ServiceSummary, ServiceTask } from '../../api/service/tasks'
import { ScooterMap } from '../../components/map'
import type { LatLng } from '../../components/map/types'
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
import { ShiftBar } from './tasks/ShiftBar'
import { useServiceLocation, useStartServiceTask } from './tasks/hooks'
import { TaskRow } from './tasks/TaskRow'
import { useIsDesktop } from './useIsDesktop'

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

/**
 * Serwis-01 · Mapa operacyjna: scooters needing intervention (polled), filter chips and the next task.
 * Phone: shift bar over the map, next task in a bottom sheet. Desktop (lg): the map fills the main area, the shift is
 * in the sidebar, and a right panel holds the next task and the prioritised task list.
 */
export default function OpsMapPage() {
  // The first chip starts active (design service-01); deselecting every chip shows all scooters again.
  const [filters, setFilters] = useState<MapFilter[]>([MAP_FILTER_ORDER[0]])
  const isDesktop = useIsDesktop()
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

  const nearestContent = (
    <>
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
    </>
  )

  return (
    <div className="relative h-[calc(100dvh-4rem)] min-h-[32rem] overflow-hidden lg:flex lg:h-dvh lg:min-h-0">
      <h1 className="sr-only">Mapa operacyjna</h1>

      <div className="relative h-full min-w-0 flex-1">
        {map.data && (
          <ScooterMap
            scooters={visible}
            zones={map.data.strefy}
            center={location}
            pinVariant={servicePinVariant}
            fill
            // Phone: the shift bar and filter chips cover the top-right corner where Leaflet puts its zoom buttons,
            // so the zoom control is off. Desktop: the chips stop short of the zoom buttons, which stay on.
            zoomControl={isDesktop}
          />
        )}
        {map.isPending && (
          <div className="bg-map flex h-full items-center justify-center">
            <Spinner size={32} />
          </div>
        )}

        <div className="absolute inset-x-5 top-5 z-[1000] flex flex-col gap-3 lg:pointer-events-none lg:top-6 lg:right-16 lg:left-6">
          {!isDesktop && summary.data && <ShiftBar summary={summary.data} />}

          <div
            role="group"
            aria-label="Filtr mapy"
            className="flex flex-wrap gap-2 lg:pointer-events-auto"
          >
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
            <div className="rounded-card bg-white p-3 shadow-md lg:pointer-events-auto">
              <ErrorState
                title="Nie udało się wczytać mapy"
                message="Nie udało się pobrać hulajnóg. Spróbuj ponownie."
                onRetry={() => map.refetch()}
              />
            </div>
          )}
          {map.data && filters.length > 0 && visible.length === 0 && (
            <p
              role="status"
              className="text-body-ui text-ink rounded-card bg-white p-3 shadow-md lg:pointer-events-auto"
            >
              Brak hulajnóg dla wybranego filtra.
            </p>
          )}
        </div>
      </div>

      {isDesktop ? (
        <aside className="border-line flex w-96 shrink-0 flex-col gap-6 overflow-y-auto border-l bg-white px-6 py-6">
          <section aria-label="Najbliższe zadanie" className="flex flex-col">
            {nearestContent}
          </section>
          <PriorityTaskList location={location} startingId={startingId} onStart={startTask} />
        </aside>
      ) : (
        <BottomSheet label="Najbliższe zadanie">{nearestContent}</BottomSheet>
      )}
    </div>
  )
}

/** Desktop panel: the open tasks in the order of the API (priority, then distance), as on the task list. */
function PriorityTaskList({
  location,
  startingId,
  onStart,
}: {
  location: LatLng
  startingId: number | null
  onStart: (task: ServiceTask) => void
}) {
  const tasks = useServiceTasks({
    status: 'otwarte',
    lat: location.lat,
    lng: location.lng,
    liczba: 100,
  })
  const rows = tasks.data?.elementy ?? []

  return (
    <section aria-labelledby="priority-tasks" className="flex flex-col gap-3">
      <h2 id="priority-tasks" className="text-ui text-ink">
        Zadania wg priorytetu
      </h2>
      {tasks.isPending && (
        <div className="flex justify-center py-6">
          <Spinner size={28} />
        </div>
      )}
      {tasks.isError && !tasks.data && (
        <ErrorState
          title="Nie udało się pobrać listy zadań"
          message="Spróbuj ponownie za chwilę."
          onRetry={() => tasks.refetch()}
          headingLevel="h3"
        />
      )}
      {tasks.data && rows.length === 0 && (
        <p className="text-body-ui text-muted">Brak otwartych zadań.</p>
      )}
      {rows.length > 0 && (
        <ul aria-label="Zadania wg priorytetu" className="flex flex-col gap-3">
          {rows.map((item) => (
            <TaskRow
              key={item.id}
              task={item}
              starting={startingId === item.id}
              onStart={() => onStart(item)}
            />
          ))}
        </ul>
      )}
    </section>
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
