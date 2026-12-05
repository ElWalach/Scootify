/**
 * Lightweight stand-in for `react-leaflet` – Leaflet needs real layout and is flaky in jsdom, so component tests
 * mock it and unit-test the logic (pin variant, labels, legend, zone styles) separately.
 *
 * Usage (the factory must be inline for `vi.mock` hoisting):
 *
 *   vi.mock('react-leaflet', () => import('../../test/mockReactLeaflet'))
 *
 * Markers render as `<button>`s containing the divIcon html, so `getByRole('button', { name })` works. The marker
 * `ref` exposes `getElement()` like Leaflet's, and `useMap()` returns a stub with `flyTo`/`setView` spies.
 */
import { useEffect, useImperativeHandle, useRef } from 'react'
import type { ReactNode, Ref } from 'react'
import { vi } from 'vitest'

export const mockMap = {
  flyTo: vi.fn(),
  setView: vi.fn(),
  getZoom: vi.fn(() => 14),
}

export const useMap = () => mockMap

export function MapContainer({ children, ...props }: { children?: ReactNode; className?: string }) {
  return (
    <div
      data-testid="map"
      className={props.className}
      aria-label={(props as Record<string, string>)['aria-label']}
    >
      {children}
    </div>
  )
}

export const TileLayer = ({ url }: { url: string }) => (
  <div data-testid="tile-layer" data-url={url} />
)
export const ZoomControl = () => null
export const CircleMarker = ({ center }: { center: { lat: number; lng: number } }) => (
  <div data-testid="user-location" data-lat={center.lat} data-lng={center.lng} />
)
export const Polygon = ({
  children,
  pathOptions,
}: {
  children?: ReactNode
  pathOptions?: { color?: string }
}) => (
  <div data-testid="zone" data-color={pathOptions?.color}>
    {children}
  </div>
)
export const Polyline = ({ positions }: { positions: [number, number][] }) => (
  <div data-testid="polyline" data-points={positions.length} />
)

// Click handlers registered by 'useMapEvents' of the latest render; tests trigger them with `fireMapClick`.
const mapEvents: { click?: (event: { latlng: { lat: number; lng: number } }) => void } = {}

/** Simulates a click on the map at the given coordinates (wrap in `act` in tests). */
export function fireMapClick(lat: number, lng: number) {
  mapEvents.click?.({ latlng: { lat, lng } })
}

export function useMapEvents(handlers: {
  click?: (event: { latlng: { lat: number; lng: number } }) => void
}) {
  useEffect(() => {
    mapEvents.click = handlers.click
  })
  return mockMap
}

export const Tooltip = ({ children }: { children?: ReactNode }) => <span>{children}</span>

type MarkerProps = {
  icon: { options: { html?: string } }
  title?: string
  zIndexOffset?: number
  eventHandlers?: { click?: () => void }
  ref?: Ref<{ getElement: () => HTMLElement | null }>
}

export function Marker({ icon, title, zIndexOffset, eventHandlers, ref }: MarkerProps) {
  const el = useRef<HTMLButtonElement>(null)
  useImperativeHandle(ref, () => ({ getElement: () => el.current }))
  return (
    <button
      ref={el}
      type="button"
      title={title}
      data-z={zIndexOffset}
      onClick={eventHandlers?.click}
      dangerouslySetInnerHTML={{ __html: icon.options.html ?? '' }}
    />
  )
}
