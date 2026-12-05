import { Battery, Search, User } from 'lucide-react'
import { useEffect, useMemo, useState } from 'react'
import { Link, Navigate } from 'react-router-dom'
import { useMe } from '../../api/auth'
import { usePricing, useScooters } from '../../api/catalog'
import { useActiveRide } from '../../api/rides'
import type { LatLng, Scooter, ScooterQuery } from '../../api/types'
import { DEFAULT_CENTER, LocateButton, ScooterMap } from '../../components/map'
import { Chip, Spinner } from '../../components/ui'
import { LG_QUERY, MD_QUERY, useMediaQuery } from '../../hooks/useMediaQuery'
import { NearbySheet } from './NearbySheet'
import { ScooterDetailsSheet } from './ScooterDetailsSheet'
import type { DetailsPresentation } from './ScooterDetailsSheet'
import type { Presentation } from './ClientPanel'

const POLL_MS = 5_000
const RADIUS_M = 3_000
const MIN_BATTERY = 50
const NEAREST_COUNT = 10
const SEARCH_DEBOUNCE_MS = 300

type Filter = 'all' | 'battery' | 'nearest'
type Held = { scooter: Scooter; until: number }

/** One-shot browser geolocation; `null` until (or unless) it succeeds → callers fall back to Kraków Rynek. */
function useUserLocation() {
  const [location, setLocation] = useState<LatLng | null>(null)
  useEffect(() => {
    if (!('geolocation' in navigator)) return
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => setLocation({ lat: coords.latitude, lng: coords.longitude }),
      () => undefined,
      { timeout: 10_000, maximumAge: 60_000 },
    )
  }, [])
  return [location, setLocation] as const
}

function useDebounced<T>(value: T, delay: number): T {
  const [debounced, setDebounced] = useState(value)
  useEffect(() => {
    const id = setTimeout(() => setDebounced(value), delay)
    return () => clearTimeout(id)
  }, [value, delay])
  return debounced
}

const round4 = (n: number) => Math.round(n * 1e4) / 1e4

/** Client-01 / Client-02: live map with filters, nearby list, details sheet and reservation. */
export default function ClientMapPage() {
  const [filter, setFilter] = useState<Filter>('all')
  const [search, setSearch] = useState('')
  const [selectedId, setSelectedId] = useState<number | null>(null)
  const [held, setHeld] = useState<Held | null>(null)
  const [location, setLocation] = useUserLocation()
  // Phones: sheets over a full-screen map. Tablets: the details become a dialog. Desktop: a fixed side panel.
  const tablet = useMediaQuery(MD_QUERY)
  const desktop = useMediaQuery(LG_QUERY)
  const listPresentation: Presentation = desktop ? 'panel' : 'sheet'
  const detailsPresentation: DetailsPresentation = desktop ? 'panel' : tablet ? 'modal' : 'sheet'

  const activeRide = useActiveRide()
  const me = useMe()
  const pricing = usePricing()

  const center = location ?? DEFAULT_CENTER
  const q = useDebounced(search.trim(), SEARCH_DEBOUNCE_MS)
  const query: ScooterQuery = {
    status: ['dostepna'],
    lat: round4(center.lat),
    lng: round4(center.lng),
    promien: RADIUS_M,
    sort: 'odleglosc',
    liczba: 100,
    ...(filter === 'battery' && { bateriaOd: MIN_BATTERY }),
    ...(q && { q }),
  }
  // Polls every 5 s; react-query pauses the interval while the tab is hidden.
  const scooters = useScooters(query, { refetchInterval: POLL_MS })

  const items = useMemo(() => {
    const all = scooters.data?.elementy ?? []
    return filter === 'nearest' ? all.slice(0, NEAREST_COUNT) : all
  }, [scooters.data, filter])

  // A reserved scooter is no longer `dostepna`, so it drops out of the polled list – keep showing it.
  const mapScooters = useMemo(
    () => (held && !items.some((s) => s.id === held.scooter.id) ? [...items, held.scooter] : items),
    [items, held],
  )
  const selected =
    (held?.scooter.id === selectedId ? held.scooter : undefined) ??
    items.find((s) => s.id === selectedId) ??
    null

  if (activeRide.data) return <Navigate to="/app/przejazd" replace />

  const tariff = pricing.data?.find((p) => p.typ === 'minutowy')

  return (
    <div className="relative h-[calc(100dvh-4rem)] min-h-[32rem] overflow-hidden lg:flex">
      <h1 className="sr-only">Mapa</h1>
      <div className="absolute inset-0 lg:relative lg:inset-auto lg:order-2 lg:min-w-0 lg:flex-1">
        <ScooterMap
          scooters={mapScooters}
          center={center}
          userLocation={location}
          selectedId={selectedId}
          onSelect={(s) => setSelectedId(s.id)}
          fill
        >
          {!selected && <LocateButton onLocate={setLocation} className="bottom-72! lg:bottom-6!" />}
        </ScooterMap>
      </div>

      {/* Phones: `contents`, so the overlays below stay positioned over the map. Desktop: the side panel. */}
      <div className="lg:border-line contents lg:order-1 lg:flex lg:w-[380px] lg:shrink-0 lg:flex-col lg:overflow-y-auto lg:border-r lg:bg-white">
        {!selected && (
          <div className="absolute inset-x-5 top-5 z-[1000] flex flex-col gap-3 lg:static lg:z-auto lg:p-5 lg:pb-0">
            <div className="rounded-card flex h-[50px] items-center gap-3 bg-white pr-2 pl-4 shadow-md">
              <Search aria-hidden size={20} className="text-muted shrink-0" />
              {/* Searches scooters by QR code prefix (`q=`); address search is out of scope. */}
              <input
                type="search"
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                placeholder="Dokąd jedziesz?"
                aria-label="Dokąd jedziesz? – szukaj hulajnogi po kodzie"
                className="text-body-ui text-ink placeholder:text-muted min-w-0 flex-1 bg-transparent outline-none"
              />
              {scooters.isFetching && !scooters.isPending && <Spinner size={16} />}
              <Link
                to="/app/profil"
                aria-label="Twój profil"
                className="bg-danger-bg text-brand flex size-8 shrink-0 items-center justify-center rounded-full"
              >
                <User aria-hidden size={16} />
              </Link>
            </div>
            <div
              className="flex gap-2 overflow-x-auto lg:flex-wrap lg:overflow-visible"
              role="group"
              aria-label="Filtry"
            >
              <Chip
                pressed={filter === 'all'}
                onClick={() => setFilter('all')}
                className="lg:whitespace-nowrap"
              >
                Wszystkie
              </Chip>
              <Chip
                pressed={filter === 'battery'}
                onClick={() => setFilter('battery')}
                className="lg:whitespace-nowrap"
              >
                <Battery aria-hidden size={16} />
                Bateria &gt; 50%
              </Chip>
              <Chip
                pressed={filter === 'nearest'}
                onClick={() => setFilter('nearest')}
                className="lg:whitespace-nowrap"
              >
                Najbliższe
              </Chip>
            </div>
          </div>
        )}

        {selected ? (
          <ScooterDetailsSheet
            key={selected.id}
            scooter={selected}
            tariff={tariff}
            balance={me.data?.saldo}
            reservedUntil={held?.scooter.id === selected.id ? held.until : null}
            presentation={detailsPresentation}
            onReserved={(scooter, until) => setHeld({ scooter, until })}
            onReleased={() => setHeld(null)}
            onClose={() => setSelectedId(null)}
          />
        ) : (
          <NearbySheet
            presentation={listPresentation}
            scooters={items}
            loading={scooters.isPending}
            failed={scooters.isError && !scooters.data}
            onRetry={() => void scooters.refetch()}
            onSelect={(s) => setSelectedId(s.id)}
          />
        )}
      </div>
    </div>
  )
}
