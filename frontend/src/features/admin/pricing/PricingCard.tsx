import clsx from 'clsx'
import { Check } from 'lucide-react'
import type { AdminPricing } from '../../../api/admin/pricing'
import { Badge, Button } from '../../../components/ui'
import { formatPLN } from '../../../lib/format'
import { PRICING_TYPE_LABEL } from './pricingSchema'

type PricingCardProps = {
  entry: AdminPricing
  onEdit: () => void
  onToggle: () => void
  toggling: boolean
}

/** One tariff: price, validity, features, featured badge, active switch and edit button. */
export function PricingCard({ entry, onEdit, onToggle, toggling }: PricingCardProps) {
  const { nazwa, typ, cena, oplataOdblokowanie, minuty, waznoscDni, opis, cechy } = entry
  const summary = [
    typ === 'pakiet' && minuty !== null ? `${minuty} minut` : null,
    waznoscDni !== null ? `ważny ${waznoscDni} dni` : null,
    oplataOdblokowanie > 0 ? `odblokowanie ${formatPLN(oplataOdblokowanie)}` : null,
  ].filter(Boolean)

  return (
    <li
      className={clsx(
        'rounded-card flex flex-col gap-4 border bg-white p-5',
        entry.wyrozniony ? 'border-brand border-2' : 'border-line',
        !entry.aktywny && 'opacity-75',
      )}
    >
      <div className="flex flex-col gap-2">
        <div className="flex flex-wrap items-center gap-2">
          <Badge tone="brand" dot={false}>
            {PRICING_TYPE_LABEL[typ]}
          </Badge>
          {entry.wyrozniony && (
            <Badge tone="warning" dot={false}>
              Wyróżniona
            </Badge>
          )}
        </div>
        <h3 className="text-h3 text-ink">{nazwa}</h3>
      </div>

      <p className="text-h2 text-brand font-sans">
        {formatPLN(cena)}
        {typ === 'minutowy' && <span className="text-body-ui text-muted"> / min</span>}
      </p>

      {(summary.length > 0 || opis) && (
        <div className="text-body-ui text-muted flex flex-col gap-1">
          {summary.length > 0 && <p>{summary.join(' · ')}</p>}
          {opis && <p>{opis}</p>}
        </div>
      )}

      {cechy.length > 0 && (
        <ul className="flex flex-col gap-1.5">
          {cechy.map((cecha) => (
            <li key={cecha} className="text-body-ui text-ink flex items-start gap-2">
              <Check aria-hidden size={16} className="text-success-fg mt-0.5 shrink-0" />
              {cecha}
            </li>
          ))}
        </ul>
      )}

      <div className="border-line mt-auto flex items-center justify-between gap-3 border-t pt-4">
        <button
          type="button"
          role="switch"
          aria-checked={entry.aktywny}
          aria-label={`Taryfa „${nazwa}” aktywna`}
          disabled={toggling}
          onClick={onToggle}
          className="text-body-ui text-ink flex cursor-pointer items-center gap-2 disabled:cursor-wait"
        >
          <span
            aria-hidden
            className={clsx(
              'relative inline-flex h-6 w-11 shrink-0 items-center rounded-full transition-colors',
              entry.aktywny ? 'bg-brand' : 'bg-line',
            )}
          >
            <span
              className={clsx(
                'size-5 rounded-full bg-white shadow transition-transform',
                entry.aktywny ? 'translate-x-5.5' : 'translate-x-0.5',
              )}
            />
          </span>
          {entry.aktywny ? 'Aktywna' : 'Nieaktywna'}
        </button>
        <Button variant="outline" size="sm" onClick={onEdit}>
          Edytuj
        </Button>
      </div>
    </li>
  )
}
