import 'leaflet/dist/leaflet.css'
import { CircleMarker, MapContainer, TileLayer, useMapEvents } from 'react-leaflet'
import type { LatLng } from '../../../components/map/types'

const OSM_TILE_URL = 'https://tile.openstreetmap.org/{z}/{x}/{y}.png'
const ATTRIBUTION =
  '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'

function ClickToPick({ onPick }: { onPick: (point: LatLng) => void }) {
  useMapEvents({ click: (e) => onPick({ lat: e.latlng.lat, lng: e.latlng.lng }) })
  return null
}

type Props = { value: LatLng; onChange: (point: LatLng) => void }

/** Small map where a click sets the scooter's coordinates. The lat/lng inputs are the keyboard-friendly path. */
export function LocationPicker({ value, onChange }: Props) {
  return (
    <div className="bg-map rounded-btn relative h-56 overflow-hidden">
      <MapContainer
        center={value}
        zoom={15}
        className="size-full"
        aria-label="Mapa – kliknij, aby ustawić lokalizację"
      >
        <TileLayer attribution={ATTRIBUTION} url={import.meta.env.VITE_TILE_URL || OSM_TILE_URL} />
        <ClickToPick onPick={onChange} />
        <CircleMarker
          center={value}
          radius={9}
          interactive={false}
          pathOptions={{
            color: 'var(--color-white)',
            weight: 3,
            fillColor: 'var(--color-brand)',
            fillOpacity: 1,
          }}
        />
      </MapContainer>
    </div>
  )
}
