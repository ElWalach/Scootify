import { useBuyPackage } from '../../../api/account'
import { ApiError } from '../../../api/client'
import { usePricing } from '../../../api/catalog'
import { Button, ErrorState, Spinner } from '../../../components/ui'
import { formatPLN } from '../../../lib/format'

/** Package / subscription offers from `/api/pricing` with "Kup" (409 BRAK_SRODKOW → message). */
export function Packages({ onBought }: { onBought: (name: string) => void }) {
  const pricing = usePricing()
  const buy = useBuyPackage()

  if (pricing.isPending) {
    return (
      <div className="flex justify-center py-6">
        <Spinner />
      </div>
    )
  }
  if (pricing.isError) {
    return <ErrorState message="Nie udało się pobrać ofert." onRetry={() => pricing.refetch()} />
  }

  const offers = pricing.data.filter((p) => p.typ !== 'minutowy')
  if (offers.length === 0) return null

  const error = buy.error
  const message = error instanceof ApiError || error instanceof Error ? error.message : undefined

  return (
    <section aria-labelledby="packages-heading" className="flex flex-col gap-3">
      <h2 id="packages-heading" className="text-h3 text-ink">
        Pakiety i abonamenty
      </h2>
      {message && (
        <p role="alert" className="text-body-ui text-danger-fg bg-danger-bg rounded-btn px-3 py-2">
          {message}
        </p>
      )}
      <ul className="flex flex-col gap-3">
        {offers.map((offer) => (
          <li
            key={offer.id}
            className="rounded-card border-line flex items-center gap-4 border bg-white p-4"
          >
            <div className="min-w-0 flex-1">
              <p className="text-ui text-ink">{offer.nazwa}</p>
              <p className="text-label text-muted">
                {[offer.minuty !== null && `${offer.minuty} min`, offer.opis]
                  .filter(Boolean)
                  .join(' · ')}
              </p>
            </div>
            <p className="text-ui text-brand whitespace-nowrap">{formatPLN(offer.cena)}</p>
            <Button
              size="sm"
              variant="outline"
              aria-label={`Kup: ${offer.nazwa}`}
              loading={buy.isPending && buy.variables === offer.id}
              disabled={buy.isPending}
              onClick={() => {
                buy.mutate(offer.id, { onSuccess: () => onBought(offer.nazwa) })
              }}
            >
              Kup
            </Button>
          </li>
        ))}
      </ul>
    </section>
  )
}
