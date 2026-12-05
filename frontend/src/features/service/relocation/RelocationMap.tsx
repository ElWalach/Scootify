import { useMemo } from 'react'
import { Polyline, useMapEvents } from 'react-leaflet'
import type { RelocationView } from '../../../api/service/relocation'
import { ScooterMap } from '../../../components/map'
import type { LatLng, Zone } from '../../../components/map/types'
import { pointInPolygon, relocationZone, routeTarget, zoneCentre } from './display'

type Props = {
  view: RelocationView
  /** The serwisant's position: the start of the route line. */
  from: LatLng
  /** Tapping inside the target zone reports the point ("Użyj pozycji z mapy"). */
  onPickPoint: (point: LatLng) => void
}

/** Map of the relocation: target zone, vehicles, and a straight route line from `from` to the next stop. */
export function RelocationMap({ view, from, onPickPoint }: Props) {
  const zone = useMemo(() => relocationZone(view), [view])
  const zones = useMemo<Zone[]>(() => (zone ? [zone] : []), [zone])
  const center = useMemo(() => zoneCentre(view), [view])
  const target = routeTarget(view)
  const scooters = useMemo(() => view.pojazdy.map((vehicle) => vehicle.hulajnoga), [view])

  return (
    <ScooterMap
      scooters={scooters}
      zones={zones}
      center={center}
      userLocation={from}
      className="lg:rounded-map h-[330px] rounded-none lg:h-[calc(100dvh-8rem)]"
    >
      {zone && <PickPointInZone ring={zone.wielokat} onPick={onPickPoint} />}
      {target && (
        <Polyline
          positions={[
            [from.lat, from.lng],
            [target.lat, target.lng],
          ]}
          pathOptions={{ color: 'var(--color-brand)', weight: 3, dashArray: '8 6' }}
          interactive={false}
        />
      )}
    </ScooterMap>
  )
}

/** Reports taps that land inside the zone polygon; taps outside are ignored. */
function PickPointInZone({
  ring,
  onPick,
}: {
  ring: [number, number][]
  onPick: (p: LatLng) => void
}) {
  useMapEvents({
    click: (event) => {
      const point = { lat: event.latlng.lat, lng: event.latlng.lng }
      if (pointInPolygon(point, ring)) onPick(point)
    },
  })
  return null
}
