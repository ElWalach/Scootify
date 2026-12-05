import type { PathOptions } from 'leaflet'
import { CircleMarker, Polygon, Polyline, useMapEvents } from 'react-leaflet'
import { MIN_POINTS } from './polygon'
import type { Point } from './polygon'

const DRAFT_STYLE: PathOptions = {
  color: 'var(--color-accent)',
  weight: 3,
  dashArray: '6 6',
  fillColor: 'var(--color-accent)',
  fillOpacity: 0.2,
}

const VERTEX_STYLE: PathOptions = {
  color: 'var(--color-white)',
  weight: 2,
  fillColor: 'var(--color-accent)',
  fillOpacity: 1,
}

type ZoneDrawLayerProps = {
  /** Vertices drawn so far, `[lat, lng]`. */
  points: Point[]
  /** Clicks add vertices only while drawing; the shape stays visible either way. */
  drawing: boolean
  onAdd: (point: Point) => void
}

/** Draft polygon for `ScooterMap` children: a click on the map adds a vertex (logic in `polygon.ts`). */
export function ZoneDrawLayer({ points, drawing, onAdd }: ZoneDrawLayerProps) {
  useMapEvents({
    click: (event) => {
      if (drawing) onAdd([event.latlng.lat, event.latlng.lng])
    },
  })

  return (
    <>
      {points.length >= MIN_POINTS ? (
        <Polygon positions={points} pathOptions={DRAFT_STYLE} interactive={false} />
      ) : (
        points.length > 1 && (
          <Polyline positions={points} pathOptions={DRAFT_STYLE} interactive={false} />
        )
      )}
      {points.map(([lat, lng], index) => (
        <CircleMarker
          key={`${lat},${lng},${index}`}
          center={{ lat, lng }}
          radius={5}
          interactive={false}
          pathOptions={VERTEX_STYLE}
        />
      ))}
    </>
  )
}
