import { usePricing } from '../../api/catalog'
import { formatPLN } from '../../lib/format'
import { PricingSection } from './PricingSection'

/** Out-of-zone parking fee (zł) – fixed by the terms (§4), not part of `/api/pricing`. */
const OUT_OF_ZONE_FEE = 20

/** `/cennik` – the price list plus a plain explanation of the two extra charges. */
export function PricingPage() {
  const pricing = usePricing()
  const unlockFee = pricing.data?.find((plan) => plan.oplataOdblokowanie > 0)?.oplataOdblokowanie

  return (
    <>
      <PricingSection
        headingLevel="h1"
        heading="Cennik"
        subheading="Proste zasady, bez ukrytych opłat."
      />
      <section aria-labelledby="oplaty-heading" className="py-16">
        <div className="mx-auto max-w-7xl px-4 md:px-8">
          <h2 id="oplaty-heading" className="text-h2 text-brand">
            Za co jeszcze płacisz?
          </h2>
          <p className="text-body-ui text-muted mt-2">
            Poza stawką za jazdę są tylko dwie opłaty – nie ma żadnych ukrytych kosztów.
          </p>
          <dl className="mt-8 grid gap-6 md:grid-cols-2">
            <div className="rounded-card border-line border bg-white p-6">
              <dt className="text-h3 text-ink">
                Opłata za odblokowanie{unlockFee !== undefined && ` – ${formatPLN(unlockFee)}`}
              </dt>
              <dd className="text-body-ui text-muted mt-2">
                Pobieramy ją jednorazowo przy każdym odblokowaniu hulajnogi w taryfie na minutę. W
                pakietach i abonamencie odblokowania są darmowe.
              </dd>
            </div>
            <div className="rounded-card border-line border bg-white p-6">
              <dt className="text-h3 text-ink">
                Opłata za parkowanie poza strefą – {formatPLN(OUT_OF_ZONE_FEE)}
              </dt>
              <dd className="text-body-ui text-muted mt-2">
                Naliczamy ją, gdy zakończysz przejazd poza strefą parkowania. Zaparkuj w strefie
                zaznaczonej na mapie, a nie zapłacisz nic ponad cennik.
              </dd>
            </div>
          </dl>
        </div>
      </section>
    </>
  )
}
