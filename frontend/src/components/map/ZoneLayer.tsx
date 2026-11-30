import { Polygon, Tooltip } from 'react-leaflet'
import { ZONE_TYPE_LABEL, zoneStyle } from './zones'
import type { Zone } from './types'

/** Renders zone polygons coloured by `typ`. Place inside a `ScooterMap` (or pass via its `zones` prop). */
export function ZoneLayer({ zones }: { zones: Zone[] }) {
  return (
    <>
      {zones.map((zone) => (
        <Polygon
          key={zone.id}
          positions={zone.wielokat}
          pathOptions={zoneStyle(zone.typ)}
          interactive={false}
        >
          <Tooltip sticky>
            {zone.nazwa} · {ZONE_TYPE_LABEL[zone.typ]}
          </Tooltip>
        </Polygon>
      ))}
    </>
  )
}
