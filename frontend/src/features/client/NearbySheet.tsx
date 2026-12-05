import { Bike } from 'lucide-react'
import { Link } from 'react-router-dom'
import type { Scooter } from '../../api/types'
import { Badge, Button, ErrorState } from '../../components/ui'
import { formatPercent } from '../../lib/format'
import { ClientPanel } from './ClientPanel'
import type { Presentation } from './ClientPanel'
import { formatDistance, scooterCount } from './mapFormat'

type NearbySheetProps = {
  /** `sheet` on phones and tablets, `panel` in the desktop side panel. */
  presentation: Presentation
  scooters: Scooter[]
  loading: boolean
  failed: boolean
  onRetry: () => void
  onSelect: (scooter: Scooter) => void
}

/**
 * "W pobliżu" of the client map: count, zone badge, list of the nearest scooters (a horizontal strip on phones,
 * a vertical list in the desktop panel), scan CTA.
 */
export function NearbySheet({
  presentation,
  scooters,
  loading,
  failed,
  onRetry,
  onSelect,
}: NearbySheetProps) {
  const zone = scooters[0]?.strefa

  return (
    <ClientPanel label="W pobliżu" presentation={presentation} className="z-[1000]">
      {failed ? (
        <ErrorState
          title="Nie udało się pobrać hulajnóg"
          message="Sprawdź połączenie i spróbuj ponownie."
          onRetry={onRetry}
        />
      ) : (
        <>
          <div className="mb-3 flex items-center justify-between gap-3" aria-live="polite">
            <h2 className="text-h3 text-ink">
              {loading ? 'Szukamy hulajnóg…' : `W pobliżu: ${scooterCount(scooters.length)}`}
            </h2>
            {zone && <Badge tone="success">Strefa: {zone.nazwa}</Badge>}
          </div>
          {!loading && scooters.length === 0 ? (
            <p className="text-body-ui text-muted bg-surface rounded-card mb-4 p-4">
              Brak dostępnych hulajnóg w pobliżu. Zmień filtr lub spróbuj za chwilę – mapa odświeża
              się automatycznie.
            </p>
          ) : (
            <ul className="-mx-5 mb-4 flex gap-3 overflow-x-auto px-5 pb-1 lg:mx-0 lg:flex-col lg:overflow-visible lg:px-0">
              {scooters.map((s) => (
                <li key={s.id} className="shrink-0">
                  <button
                    type="button"
                    onClick={() => onSelect(s)}
                    className="border-line rounded-card hover:bg-surface flex h-[91px] w-[110px] flex-col items-start justify-between border bg-white p-3 text-left lg:h-auto lg:w-full lg:flex-row lg:items-center lg:justify-start lg:gap-3"
                  >
                    <Bike aria-hidden size={22} className="text-brand" />
                    <span className="text-ui text-ink">{s.kodQr}</span>
                    <span className="text-label text-muted">
                      {formatPercent(s.bateria)}
                      {s.odleglosc !== undefined && ` · ${formatDistance(s.odleglosc)}`}
                    </span>
                  </button>
                </li>
              ))}
            </ul>
          )}
        </>
      )}
      <Button as={Link} to="/app/odblokuj" fullWidth>
        Skanuj QR i jedź
      </Button>
    </ClientPanel>
  )
}
