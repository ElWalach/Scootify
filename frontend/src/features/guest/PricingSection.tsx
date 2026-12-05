import clsx from 'clsx'
import { Check } from 'lucide-react'
import { Link } from 'react-router-dom'
import { usePricing } from '../../api/catalog'
import type { Pricing, PricingType } from '../../api/types'
import { Badge, Button, ErrorState } from '../../components/ui'
import { formatPLN } from '../../lib/format'

const UNIT: Record<PricingType, string> = {
  minutowy: '/ min',
  pakiet: '/ pakiet',
  abonament: '/ miesiąc',
}

/** "99,00 zł" → "99 zł" (the design drops empty grosze), "0,59 zł" stays. */
const formatPrice = (amount: number) => formatPLN(amount).replace(/,00(?=\s)/, '')

type PricingSectionProps = {
  /** Anchor id of the section (home links to `#cennik`). */
  id?: string
  heading?: string
  subheading?: string
  /** Use `h1` when the section is the main content of a page (e.g. `/cennik`). */
  headingLevel?: 'h1' | 'h2'
  /** Where the "Wybierz" buttons lead. */
  ctaTo?: string
  className?: string
}

/** Plan names and the error state sit one level below the section heading (`h1` on /cennik, `h2` on home). */
type ItemHeading = 'h2' | 'h3'

function PricingCard({
  plan,
  ctaTo,
  headingLevel: Heading,
}: {
  plan: Pricing
  ctaTo: string
  headingLevel: ItemHeading
}) {
  return (
    <li
      className={clsx(
        'rounded-card flex flex-col gap-3 bg-white p-8',
        plan.wyrozniony ? 'border-brand border-2' : 'border-line border',
      )}
    >
      {plan.wyrozniony && (
        <Badge tone="warning" className="self-start">
          Najpopularniejszy
        </Badge>
      )}
      <Heading className="text-h3 text-ink">{plan.nazwa}</Heading>
      <p className="flex items-baseline gap-2">
        <span className="text-h1 text-brand font-display">{formatPrice(plan.cena)}</span>
        <span className="text-body-ui text-muted">{UNIT[plan.typ]}</span>
      </p>
      {plan.opis && <p className="text-body-ui text-muted">{plan.opis}</p>}
      <ul className="border-line mt-2 flex flex-1 flex-col gap-3 border-t pt-4">
        {plan.cechy.map((cecha) => (
          <li key={cecha} className="text-body-ui text-ink flex items-center gap-2.5">
            <Check aria-hidden size={18} className="text-success-fg shrink-0" />
            {cecha}
          </li>
        ))}
      </ul>
      <Button
        as={Link}
        to={ctaTo}
        variant={plan.wyrozniony ? 'primary' : 'outline'}
        fullWidth
        aria-label={`Wybierz: ${plan.nazwa}`}
        className="mt-3"
      >
        Wybierz
      </Button>
    </li>
  )
}

function PricingSkeleton() {
  return (
    <ul
      aria-busy="true"
      aria-label="Ładowanie cennika"
      className="grid gap-6 md:grid-cols-3"
      data-testid="pricing-skeleton"
    >
      {[0, 1, 2].map((i) => (
        <li key={i} className="rounded-card border-line h-80 animate-pulse border bg-white" />
      ))}
    </ul>
  )
}

/** Price-list cards from `GET /api/pricing`; reused by the home page and `/cennik`. */
export function PricingSection({
  id = 'cennik',
  heading = 'Cennik',
  subheading = 'Proste zasady, bez ukrytych opłat.',
  headingLevel = 'h2',
  ctaTo = '/rejestracja',
  className,
}: PricingSectionProps) {
  const pricing = usePricing()
  const Heading = headingLevel
  const headingId = `${id}-heading`
  const itemHeading: ItemHeading = headingLevel === 'h1' ? 'h2' : 'h3'

  return (
    <section id={id} aria-labelledby={headingId} className={clsx('bg-surface py-16', className)}>
      <div className="mx-auto max-w-7xl px-4 md:px-8">
        <Heading id={headingId} className="text-h2 text-brand">
          {heading}
        </Heading>
        {subheading && <p className="text-body-ui text-muted mt-2">{subheading}</p>}
        <div className="mt-8" aria-live="polite">
          {pricing.isPending ? (
            <PricingSkeleton />
          ) : pricing.isError ? (
            <ErrorState
              title="Nie udało się pobrać cennika"
              message="Spróbuj ponownie za chwilę."
              onRetry={() => void pricing.refetch()}
              headingLevel={itemHeading}
            />
          ) : (
            <ul className="grid items-start gap-6 md:grid-cols-3">
              {pricing.data.map((plan) => (
                <PricingCard key={plan.id} plan={plan} ctaTo={ctaTo} headingLevel={itemHeading} />
              ))}
            </ul>
          )}
        </div>
      </div>
    </section>
  )
}
