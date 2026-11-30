import clsx from 'clsx'
import { LocateFixed } from 'lucide-react'
import { useState } from 'react'
import { useMap } from 'react-leaflet'
import type { LatLng } from './types'

type LocateButtonProps = {
  /** Called with the user's position; keep it in state and pass it as `ScooterMap.userLocation`. */
  onLocate?: (position: LatLng) => void
  className?: string
}

const MESSAGES = {
  unsupported: 'Twoja przeglądarka nie obsługuje lokalizacji.',
  failed: 'Nie udało się ustalić Twojej lokalizacji.',
} as const

/** "Pokaż moją lokalizację" – must be rendered inside `ScooterMap` (uses `useMap`). */
export function LocateButton({ onLocate, className }: LocateButtonProps) {
  const map = useMap()
  const [error, setError] = useState<keyof typeof MESSAGES | null>(null)

  function locate() {
    if (!('geolocation' in navigator)) {
      setError('unsupported')
      return
    }
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => {
        setError(null)
        const position = { lat: coords.latitude, lng: coords.longitude }
        map.flyTo(position, Math.max(map.getZoom(), 15))
        onLocate?.(position)
      },
      () => setError('failed'),
      { enableHighAccuracy: true, timeout: 10_000 },
    )
  }

  return (
    <div
      className={clsx(
        'absolute right-4 bottom-6 z-[1000] flex flex-col items-end gap-2',
        className,
      )}
    >
      {error && (
        <p role="status" className="text-label rounded-btn bg-white px-3 py-2 shadow-md">
          {MESSAGES[error]}
        </p>
      )}
      <button
        type="button"
        onClick={locate}
        aria-label="Pokaż moją lokalizację"
        className="text-brand hover:bg-surface flex size-11 items-center justify-center rounded-full bg-white shadow-md"
      >
        <LocateFixed aria-hidden size={20} />
      </button>
    </div>
  )
}
