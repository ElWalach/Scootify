import { useEffect, useState } from 'react'
import type { ChecklistKey, RelocationView } from '../../../api/service/relocation'
import { useDeliverVehicle } from '../../../api/service/relocation'
import { ApiError } from '../../../api/client'
import type { ServiceTaskScooter } from '../../../api/service/tasks'
import type { LatLng } from '../../../components/map/types'
import { Button, Checkbox, Modal } from '../../../components/ui'
import { ControlPhotoInput } from './ControlPhotoInput'

type Props = {
  taskId: number
  /** Vehicle being delivered; `null` closes the dialog. */
  vehicle: ServiceTaskScooter | null
  view: RelocationView
  /** Point the serwisant tapped inside the zone on the map, for "Użyj pozycji z mapy". */
  pickedPoint: LatLng | null
  onClose: () => void
}

type Position = { point: LatLng; source: 'gps' | 'map' }

const GENERIC_ERROR = 'Nie udało się dostarczyć pojazdu. Spróbuj ponownie.'

/** Opens on top of the map; the form remounts on every open, so the photo and checks start empty. */
export function DeliverDialog(props: Props) {
  const { vehicle, onClose } = props
  return (
    <Modal
      open={vehicle !== null}
      onClose={onClose}
      title={vehicle ? `Dostarczenie: ${vehicle.kodQr}` : 'Dostarczenie'}
    >
      {vehicle && <DeliverForm key={vehicle.id} {...props} vehicle={vehicle} />}
    </Modal>
  )
}

function DeliverForm({
  taskId,
  vehicle,
  view,
  pickedPoint,
  onClose,
}: Props & { vehicle: ServiceTaskScooter }) {
  const deliver = useDeliverVehicle(taskId)
  const [photo, setPhoto] = useState<File | null>(null)
  const [checks, setChecks] = useState<Record<ChecklistKey, boolean>>({
    nie_blokuje_chodnika: false,
    stoi_pionowo: false,
    w_strefie: false,
  })
  const [position, setPosition] = useState<Position | null>(null)
  const [gps, setGps] = useState<'loading' | 'unavailable'>(() =>
    'geolocation' in navigator ? 'loading' : 'unavailable',
  )
  const [formError, setFormError] = useState<string | null>(null)
  const [serverError, setServerError] = useState<string | null>(null)

  useEffect(() => {
    if (!('geolocation' in navigator)) return
    navigator.geolocation.getCurrentPosition(
      ({ coords }) =>
        setPosition({ point: { lat: coords.latitude, lng: coords.longitude }, source: 'gps' }),
      () => setGps('unavailable'),
      { timeout: 10_000, maximumAge: 60_000 },
    )
  }, [])

  const submit = () => {
    setServerError(null)
    if (!photo) return setFormError('Zrób zdjęcie kontrolne, zanim potwierdzisz.')
    if (!view.checklista.every((item) => checks[item.klucz]))
      return setFormError('Zaznacz wszystkie punkty listy kontrolnej.')
    if (!position)
      return setFormError('Brak pozycji GPS. Użyj pozycji z mapy albo spróbuj ponownie.')
    setFormError(null)
    deliver.mutate(
      {
        scooterId: vehicle.id,
        zdjecie: photo,
        szerokosc: position.point.lat,
        dlugosc: position.point.lng,
        checklista: view.checklista.map((item) => item.klucz),
      },
      {
        onSuccess: onClose,
        onError: (error) =>
          setServerError(error instanceof ApiError ? error.komunikat : GENERIC_ERROR),
      },
    )
  }

  return (
    <form
      noValidate
      onSubmit={(e) => {
        e.preventDefault()
        submit()
      }}
      className="flex flex-col gap-5"
    >
      <ControlPhotoInput file={photo} onChange={setPhoto} />

      <fieldset className="flex flex-col gap-2">
        <legend className="text-ui text-ink mb-2">Lokalizacja</legend>
        <p className="text-body-ui text-ink" aria-live="polite">
          {position
            ? `GPS: ${position.point.lat.toFixed(5)}, ${position.point.lng.toFixed(5)}${
                position.source === 'map' ? ' (pozycja z mapy)' : ''
              }`
            : gps === 'loading'
              ? 'Pobieranie pozycji GPS…'
              : 'Brak pozycji GPS.'}
        </p>
        <div>
          <Button
            variant="outline"
            size="sm"
            disabled={!pickedPoint}
            onClick={() => {
              if (pickedPoint) setPosition({ point: pickedPoint, source: 'map' })
            }}
          >
            Użyj pozycji z mapy
          </Button>
          {!pickedPoint && (
            <p className="text-label text-muted mt-1">
              Przed otwarciem tego okna stuknij w strefę na mapie, aby wskazać punkt.
            </p>
          )}
        </div>
      </fieldset>

      <fieldset className="flex flex-col gap-3">
        <legend className="text-ui text-ink mb-1">Lista kontrolna</legend>
        {view.checklista.map((item) => (
          <Checkbox
            key={item.klucz}
            label={item.opis}
            checked={checks[item.klucz]}
            onChange={(e) => setChecks((prev) => ({ ...prev, [item.klucz]: e.target.checked }))}
          />
        ))}
      </fieldset>

      {(formError || serverError) && (
        <p role="alert" className="text-body-ui text-danger-fg">
          {serverError ?? formError}
        </p>
      )}

      <Button type="submit" fullWidth loading={deliver.isPending}>
        Potwierdź zaparkowanie
      </Button>
    </form>
  )
}
