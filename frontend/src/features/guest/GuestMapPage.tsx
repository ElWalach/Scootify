import { LockOpen, X } from 'lucide-react'
import { useId, useState } from 'react'
import { Link } from 'react-router-dom'
import { useScooters, useZones } from '../../api/catalog'
import type { ScooterQuery } from '../../api/types'
import { MapLegend, ScooterMap, pinVariant } from '../../components/map'
import type { LegendCounts } from '../../components/map'
import { Button, Checkbox, Chip, EmptyState, ErrorState, Spinner } from '../../components/ui'

const POLL_MS = 30_000
const MIN_BATTERY = 50

function LoginPrompt({ className }: { className?: string }) {
  return (
    <div className={className}>
      <Button as={Link} to="/logowanie?next=/app" size="sm">
        Zaloguj się
      </Button>
      <Button as={Link} to="/rejestracja" variant="outline" size="sm">
        Załóż konto
      </Button>
    </div>
  )
}

export function GuestMapPage() {
  const [highBattery, setHighBattery] = useState(false)
  const [showZones, setShowZones] = useState(true)
  const [selectedId, setSelectedId] = useState<number | null>(null)
  const popupTitleId = useId()

  const query: ScooterQuery = {
    status: ['dostepna'],
    liczba: 100,
    ...(highBattery && { bateriaOd: MIN_BATTERY }),
  }
  const scooters = useScooters(query, { refetchInterval: POLL_MS })
  const zones = useZones()

  const items = scooters.data?.elementy ?? []
  const selected = items.find((s) => s.id === selectedId) ?? null
  const counts: LegendCounts = { available: 0, lowBattery: 0 }
  for (const s of items) {
    const v = pinVariant(s)
    counts[v] = (counts[v] ?? 0) + 1
  }
  const empty = scooters.isSuccess && items.length === 0
  const failed = scooters.isError && !scooters.data

  return (
    <div className="flex flex-col lg:h-[calc(100dvh-4rem)] lg:flex-row">
      <aside className="border-line flex flex-col gap-5 border-b bg-white p-4 lg:w-[400px] lg:shrink-0 lg:overflow-y-auto lg:border-r lg:border-b-0 lg:p-8">
        <h1 className="text-h2 text-brand">Mapa hulajnóg</h1>
        <p className="text-ui text-ink" aria-live="polite">
          {scooters.isSuccess ? `Dostępne teraz: ${scooters.data.razem}` : 'Dostępne teraz: …'}
        </p>
        <div className="flex flex-wrap gap-2" role="group" aria-label="Filtry">
          <Chip pressed={!highBattery} onClick={() => setHighBattery(false)}>
            Wszystkie
          </Chip>
          <Chip pressed={highBattery} onClick={() => setHighBattery(true)}>
            Bateria &gt; 50%
          </Chip>
        </div>
        <Checkbox
          label="Pokaż strefy"
          checked={showZones}
          onChange={(e) => setShowZones(e.target.checked)}
        />
        <MapLegend
          counts={counts}
          zones={showZones ? [...new Set((zones.data ?? []).map((z) => z.typ))] : []}
        />
        <div className="rounded-card bg-danger-bg mt-auto hidden flex-col gap-3 p-5 lg:flex">
          <LockOpen aria-hidden className="text-brand" />
          <h2 className="text-h3 text-brand">Chcesz wypożyczyć?</h2>
          <p className="text-body-ui text-ink">
            Zaloguj się lub załóż konto, aby zobaczyć szczegóły pojazdu i odblokować hulajnogę.
          </p>
          <LoginPrompt className="flex flex-wrap gap-2" />
        </div>
      </aside>

      <div className="relative h-[70dvh] min-h-96 flex-1 lg:h-auto">
        <ScooterMap
          scooters={items}
          zones={showZones ? (zones.data ?? []) : []}
          selectedId={selected?.id ?? null}
          onSelect={(s) => setSelectedId(s.id)}
          hideDetails
          className="absolute inset-0 min-h-0"
        />
        {scooters.isPending && (
          <div className="absolute top-4 left-4 z-[1000] rounded-full bg-white p-2 shadow-md">
            <Spinner />
          </div>
        )}
        {(empty || failed) && (
          <div className="rounded-card absolute inset-x-4 top-4 z-[1000] mx-auto max-w-md bg-white shadow-md">
            {failed ? (
              <ErrorState
                message="Nie udało się pobrać hulajnóg. Spróbuj ponownie."
                onRetry={() => void scooters.refetch()}
              />
            ) : (
              <EmptyState
                title="Brak dostępnych hulajnóg"
                description={
                  highBattery
                    ? 'Żadna hulajnoga nie ma teraz baterii powyżej 50%. Zmień filtr.'
                    : 'Spróbuj ponownie za chwilę – mapa odświeża się automatycznie.'
                }
              />
            )}
          </div>
        )}
        {selected && (
          <section
            aria-labelledby={popupTitleId}
            className="rounded-card absolute inset-x-4 bottom-4 z-[1000] mx-auto flex max-w-sm flex-col gap-3 bg-white p-5 shadow-md"
          >
            <button
              type="button"
              aria-label="Zamknij"
              onClick={() => setSelectedId(null)}
              className="text-muted hover:text-ink absolute top-3 right-3"
            >
              <X aria-hidden size={20} />
            </button>
            <h2 id={popupTitleId} className="text-h3 text-brand pr-6">
              Zaloguj się, aby wypożyczyć
            </h2>
            <p className="text-body-ui text-ink">
              Szczegóły hulajnogi i odblokowanie są dostępne po zalogowaniu.
            </p>
            <LoginPrompt className="flex flex-wrap gap-2" />
          </section>
        )}
      </div>
    </div>
  )
}
