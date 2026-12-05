import { Check, ChevronLeft, MapPin, Truck } from 'lucide-react'
import type { LucideIcon } from 'lucide-react'
import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { ApiError } from '../../api/client'
import type { RelocationVehicle, RelocationVehicleStatus } from '../../api/service/relocation'
import { usePickupVehicle, useRelocation } from '../../api/service/relocation'
import type { ServiceTaskScooter } from '../../api/service/tasks'
import { distanceMeters } from '../../components/map'
import type { LatLng } from '../../components/map/types'
import { Badge, Button, ErrorState, Spinner } from '../../components/ui'
import { DeliverDialog } from './relocation/DeliverDialog'
import { deliveredCount, isRelocationDone, VEHICLE_STATUS } from './relocation/display'
import { RelocationMap } from './relocation/RelocationMap'
import { formatDistance } from './tasks/display'
import { useServiceLocation } from './tasks/hooks'

const VEHICLE_ICON: Record<RelocationVehicleStatus, LucideIcon> = {
  do_pobrania: MapPin,
  w_vanie: Truck,
  dostarczona: Check,
}

/** Relokacja (`/serwis/relokacja/:id`, service-05): map of the zone, vehicle list, pickup and delivery. */
export default function RelocationPage() {
  const { id } = useParams()
  const taskId = Number(id)
  if (!Number.isInteger(taskId) || taskId <= 0) {
    return <ErrorState title="Nie ma takiego zadania" message="Sprawdź adres i spróbuj ponownie." />
  }
  return <RelocationScreen taskId={taskId} />
}

function RelocationScreen({ taskId }: { taskId: number }) {
  const relocation = useRelocation(taskId)
  const pickup = usePickupVehicle(taskId)
  const here = useServiceLocation()
  const [pickedPoint, setPickedPoint] = useState<LatLng | null>(null)
  const [deliverFor, setDeliverFor] = useState<ServiceTaskScooter | null>(null)
  const [actionError, setActionError] = useState<string | null>(null)

  if (relocation.isPending) {
    return (
      <div className="flex justify-center py-16">
        <Spinner />
      </div>
    )
  }
  if (relocation.isError) {
    const message =
      relocation.error instanceof ApiError && relocation.error.status === 404
        ? 'Nie znaleziono tej relokacji.'
        : 'Nie udało się wczytać relokacji. Spróbuj ponownie.'
    return <ErrorState title="Nie udało się wczytać" message={message} />
  }

  const view = relocation.data
  const { done, total } = deliveredCount(view)
  const finished = isRelocationDone(view)
  const inVan = view.pojazdy.find((vehicle) => vehicle.status === 'w_vanie')

  const pick = (vehicle: RelocationVehicle) => {
    setActionError(null)
    pickup.mutate(vehicle.hulajnoga.id, {
      onError: (error) => setActionError(errorText(error)),
    })
  }

  return (
    // Phone: map over the card. Desktop (lg): map on the left, the vehicle card on the right.
    <section
      aria-labelledby="relocation-title"
      className="flex flex-col lg:grid lg:grid-cols-[minmax(0,1fr)_26rem] lg:items-start lg:gap-6 lg:p-8"
    >
      <div className="relative">
        <RelocationMap view={view} from={here} onPickPoint={setPickedPoint} />
        <Link
          to="/serwis/zadania"
          aria-label="Wstecz"
          className="text-ink absolute top-3 left-5 z-[1000] flex size-11 items-center justify-center rounded-full bg-white shadow-md"
        >
          <ChevronLeft aria-hidden size={22} />
        </Link>
      </div>

      <div className="rounded-t-map lg:rounded-card lg:border-line relative -mt-6 flex flex-col bg-white px-5 pt-6 pb-6 shadow-xl lg:mt-0 lg:border lg:px-6 lg:shadow-md">
        <header className="flex items-start justify-between gap-3">
          <h1 id="relocation-title" className="text-h3 text-ink">
            {view.strefaDocelowa ? `Relokacja → ${view.strefaDocelowa.nazwa}` : 'Relokacja'}
          </h1>
          <Badge tone="warning">{`${done} / ${total}`}</Badge>
        </header>

        <ul
          aria-label="Pojazdy relokacji"
          className="rounded-card border-line mt-4 divide-y border"
        >
          {view.pojazdy.map((vehicle) => {
            const Icon = VEHICLE_ICON[vehicle.status]
            const status = VEHICLE_STATUS[vehicle.status]
            const meters =
              vehicle.status === 'do_pobrania'
                ? formatDistance(
                    distanceMeters(here, {
                      lat: vehicle.hulajnoga.szerokosc,
                      lng: vehicle.hulajnoga.dlugosc,
                    }),
                  )
                : null
            return (
              <li
                key={vehicle.hulajnoga.id}
                className="flex flex-wrap items-center gap-x-3 gap-y-2 px-4 py-3"
              >
                <Icon aria-hidden size={18} className="text-ink shrink-0" />
                <span className="text-ui text-ink font-semibold">{vehicle.hulajnoga.kodQr}</span>
                <div className="ml-auto flex items-center gap-2">
                  <Badge tone={status.tone}>
                    {meters ? `${status.label} · ${meters}` : status.label}
                  </Badge>
                  {vehicle.status === 'do_pobrania' && (
                    <Button
                      size="sm"
                      variant="outline"
                      aria-label={`Odbierz ${vehicle.hulajnoga.kodQr}`}
                      loading={pickup.isPending && pickup.variables === vehicle.hulajnoga.id}
                      onClick={() => pick(vehicle)}
                    >
                      Odbierz
                    </Button>
                  )}
                  {vehicle.status === 'w_vanie' && (
                    <Button
                      size="sm"
                      aria-label={`Dostarcz ${vehicle.hulajnoga.kodQr}`}
                      onClick={() => setDeliverFor(vehicle.hulajnoga)}
                    >
                      Dostarcz
                    </Button>
                  )}
                </div>
              </li>
            )
          })}
        </ul>

        {actionError && (
          <p role="alert" className="text-body-ui text-danger-fg mt-3">
            {actionError}
          </p>
        )}

        {finished ? (
          <div
            role="status"
            className="rounded-card bg-success-bg mt-6 flex flex-col items-center gap-3 p-5 text-center"
          >
            <h2 className="text-h3 text-success-fg">Relokacja zakończona</h2>
            <p className="text-body-ui text-ink">Wszystkie pojazdy są dostarczone do strefy.</p>
            <Button as={Link} to="/serwis/zadania" fullWidth>
              Wróć do zadań
            </Button>
          </div>
        ) : (
          <Button
            fullWidth
            className="mt-6"
            disabled={!inVan}
            onClick={() => inVan && setDeliverFor(inVan.hulajnoga)}
          >
            Potwierdź zaparkowanie
          </Button>
        )}
      </div>

      <DeliverDialog
        taskId={taskId}
        vehicle={deliverFor}
        view={view}
        pickedPoint={pickedPoint}
        onClose={() => setDeliverFor(null)}
      />
    </section>
  )
}

function errorText(error: unknown): string {
  return error instanceof ApiError
    ? error.komunikat
    : 'Nie udało się odebrać pojazdu. Spróbuj ponownie.'
}
