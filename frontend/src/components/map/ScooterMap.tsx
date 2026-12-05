import 'leaflet/dist/leaflet.css'
import './map.css'
import clsx from 'clsx'
import type { Marker as LeafletMarker } from 'leaflet'
import { useEffect, useMemo, useRef } from 'react'
import type { ReactNode } from 'react'
import { CircleMarker, MapContainer, Marker, TileLayer, ZoomControl, useMap } from 'react-leaflet'
import { MapLegend } from './MapLegend'
import type { LegendCounts } from './MapLegend'
import { createPinIcon } from './pinIcon'
import { pinVariant as defaultPinVariant, scooterLabel } from './pins'
import { ZoneLayer } from './ZoneLayer'
import type { LatLng, PinVariant, Scooter, Zone, ZoneType } from './types'

/** Kraków, Rynek Główny. */
export const DEFAULT_CENTER: LatLng = { lat: 50.0614, lng: 19.9372 }
export const DEFAULT_ZOOM = 14

const OSM_TILE_URL = 'https://tile.openstreetmap.org/{z}/{x}/{y}.png'
const ATTRIBUTION =
  '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'

/** What a pin needs. A full `Scooter` fits, and so do the leaner scooters of the service map. */
export type MapPin = Pick<Scooter, 'id' | 'kodQr' | 'status' | 'bateria' | 'szerokosc' | 'dlugosc'>

export type ScooterMapProps<T extends MapPin = Scooter> = {
  scooters: T[]
  zones?: Zone[]
  center?: LatLng
  selectedId?: number | null
  onSelect?: (scooter: T) => void
  pinVariant?: (scooter: T) => PinVariant
  userLocation?: LatLng | null
  showLegend?: boolean
  /** Guests: pins are labelled generically ("Hulajnoga dostępna") instead of with code and battery. */
  hideDetails?: boolean
  /**
   * Fill mode: the map is `absolute inset-0` and covers its nearest positioned ancestor, so the parent must be
   * `relative` and have a definite size. Without it the map is `relative min-h-64 w-full` and takes its height from
   * `className` (e.g. `h-72`). Never combine with position or min-height utilities in `className`.
   */
  fill?: boolean
  /**
   * Extra styling for the wrapper (size, margins, colours). Do not pass position (`relative`, `absolute`, `inset-*`)
   * or min-height (`min-h-*`) utilities here: they conflict with the defaults chosen by `fill`.
   */
  className?: string
  /** Extra layers/controls rendered inside the map (e.g. `LocateButton`). */
  children?: ReactNode
  /** Zoom +/- buttons (top right). Pages with an overlay under that corner turn them off; pinch-zoom still works. */
  zoomControl?: boolean
}

function Recenter({ center }: { center: LatLng }) {
  const map = useMap()
  const { lat, lng } = center
  useEffect(() => {
    map.setView({ lat, lng }, map.getZoom())
  }, [map, lat, lng])
  return null
}

type ScooterMarkerProps<T extends MapPin> = {
  scooter: T
  variant: PinVariant
  label: string
  selected: boolean
  onSelect?: (scooter: T) => void
}

function ScooterMarker<T extends MapPin>({
  scooter,
  variant,
  label,
  selected,
  onSelect,
}: ScooterMarkerProps<T>) {
  const ref = useRef<LeafletMarker>(null)
  const icon = useMemo(() => createPinIcon(variant, label), [variant, label])

  // Selection is toggled on the marker element (not by swapping the icon) so keyboard focus survives a re-render.
  useEffect(() => {
    const el = ref.current?.getElement()
    if (!el) return
    el.classList.toggle('scootify-pin--selected', selected)
    el.setAttribute('aria-pressed', String(selected))
  }, [icon, selected])

  return (
    <Marker
      ref={ref}
      position={[scooter.szerokosc, scooter.dlugosc]}
      icon={icon}
      title={label}
      keyboard
      zIndexOffset={selected ? 1000 : 0}
      eventHandlers={{ click: () => onSelect?.(scooter) }}
    />
  )
}

function legendCounts<T>(scooters: T[], variantOf: (s: T) => PinVariant): LegendCounts {
  const counts: LegendCounts = { available: 0, lowBattery: 0 }
  for (const s of scooters) {
    const v = variantOf(s)
    counts[v] = (counts[v] ?? 0) + 1
  }
  return counts
}

export function ScooterMap<T extends MapPin = Scooter>({
  scooters,
  zones = [],
  center = DEFAULT_CENTER,
  selectedId = null,
  onSelect,
  pinVariant = defaultPinVariant,
  userLocation,
  showLegend = false,
  hideDetails = false,
  fill = false,
  className,
  children,
  zoomControl = true,
}: ScooterMapProps<T>) {
  const zoneTypes = useMemo(() => [...new Set(zones.map((z) => z.typ))] as ZoneType[], [zones])

  return (
    // The region is the landmark for the map; `aria-label` is not allowed on the Leaflet div itself.
    <div
      role="region"
      aria-label="Mapa hulajnóg"
      className={clsx(
        'bg-map isolate overflow-hidden',
        fill ? 'absolute inset-0' : 'relative min-h-64 w-full',
        className,
      )}
    >
      <MapContainer
        center={center}
        zoom={DEFAULT_ZOOM}
        zoomControl={false}
        className="bg-map absolute inset-0"
      >
        <TileLayer attribution={ATTRIBUTION} url={import.meta.env.VITE_TILE_URL || OSM_TILE_URL} />
        {zoomControl && (
          <ZoomControl position="topright" zoomInTitle="Przybliż" zoomOutTitle="Oddal" />
        )}
        <Recenter center={center} />
        {zones.length > 0 && <ZoneLayer zones={zones} />}
        {scooters.map((scooter) => {
          const variant = pinVariant(scooter)
          return (
            <ScooterMarker
              key={scooter.id}
              scooter={scooter}
              variant={variant}
              label={scooterLabel(scooter, variant, hideDetails)}
              selected={scooter.id === selectedId}
              onSelect={onSelect}
            />
          )
        })}
        {userLocation && (
          <CircleMarker
            center={userLocation}
            radius={8}
            interactive={false}
            pathOptions={{
              color: 'var(--color-white)',
              weight: 3,
              fillColor: 'var(--color-info-fg)',
              fillOpacity: 1,
            }}
          />
        )}
        {children}
      </MapContainer>
      {showLegend && (
        <MapLegend
          counts={legendCounts(scooters, pinVariant)}
          zones={zoneTypes}
          className="absolute bottom-4 left-4 z-[1000] w-56 shadow-md"
        />
      )}
    </div>
  )
}
