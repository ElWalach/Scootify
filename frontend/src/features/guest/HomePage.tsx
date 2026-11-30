import { Check, MapPin, ScanLine, Star } from 'lucide-react'
import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { useScooters, useStats } from '../../api/catalog'
import type { ScooterQuery } from '../../api/types'
import { MapLegend, ScooterMap } from '../../components/map'
import { Accordion, Badge, Button } from '../../components/ui'
import { HOME_FAQ } from './faq'
import { PricingSection } from './PricingSection'

const AVAILABLE_QUERY: ScooterQuery = { status: ['dostepna'], liczba: 50 }

const integer = new Intl.NumberFormat('pl-PL', { useGrouping: 'always' })
const rating = new Intl.NumberFormat('pl-PL', {
  minimumFractionDigits: 1,
  maximumFractionDigits: 1,
})

const STEPS: { icon: ReactNode; title: string; text: string }[] = [
  {
    icon: <MapPin aria-hidden size={26} />,
    title: 'Znajdź hulajnogę',
    text: 'Sprawdź na mapie dostępne pojazdy w Twojej okolicy w czasie rzeczywistym.',
  },
  {
    icon: <ScanLine aria-hidden size={26} />,
    title: 'Zeskanuj i odblokuj',
    text: 'Zeskanuj kod QR na kierownicy — hulajnoga odblokuje się w sekundę.',
  },
  {
    icon: <Check aria-hidden size={26} />,
    title: 'Jedź i zaparkuj',
    text: 'Po przejeździe zaparkuj w strefie i zakończ wypożyczenie w aplikacji.',
  },
]

/** Static map preview: not draggable/focusable (`inert`), pins carry guest-safe generic labels. */
function MapPreview({ className }: { className?: string }) {
  const scooters = useScooters(AVAILABLE_QUERY)
  return (
    <div
      inert
      role="img"
      aria-label="Podgląd mapy z dostępnymi hulajnogami"
      className="pointer-events-none"
    >
      <ScooterMap scooters={scooters.data?.elementy ?? []} hideDetails className={className} />
    </div>
  )
}

function StatValue({ loading, children }: { loading: boolean; children: ReactNode }) {
  return loading ? (
    <span
      aria-hidden
      data-testid="stat-skeleton"
      className="bg-brand-2 inline-block h-9 w-20 animate-pulse rounded"
    />
  ) : (
    children
  )
}

function Hero() {
  const stats = useStats()
  const loading = stats.isPending
  const data = stats.data
  const dash = '–'

  return (
    <section className="bg-brand text-white">
      <div className="mx-auto grid max-w-7xl items-center gap-10 px-4 py-12 md:px-8 lg:grid-cols-2 lg:py-16">
        <div className="flex flex-col items-start gap-6">
          {data && (
            <Badge tone="warning">
              {integer.format(data.dostepne)} nowych hulajnóg w Twoim mieście
            </Badge>
          )}
          <h1 className="text-h1 text-white">Zarządzaj flotą. Jedź dalej.</h1>
          <p className="text-body max-w-xl text-white/80">
            Inteligentne zarządzanie flotą hulajnóg elektrycznych. Znajdź pojazd na mapie, odblokuj
            go jednym kliknięciem i ruszaj w drogę.
          </p>
          <div className="flex flex-wrap gap-3">
            <Button as={Link} to="/mapa" variant="accent">
              Znajdź hulajnogę
            </Button>
            <Button as="a" href="#cennik" variant="outline">
              Zobacz cennik
            </Button>
          </div>
          <dl className="mt-2 flex flex-wrap gap-x-10 gap-y-4" aria-live="polite">
            <div>
              <dd className="text-h2 text-accent font-sans">
                <StatValue loading={loading}>
                  {data ? `${integer.format(data.pojazdy)}+` : dash}
                </StatValue>
              </dd>
              <dt className="text-body-ui text-white/80">pojazdów w mieście</dt>
            </div>
            <div>
              <dd className="text-h2 text-accent font-sans">24/7</dd>
              <dt className="text-body-ui text-white/80">dostępność usługi</dt>
            </div>
            <div>
              <dd className="text-h2 text-accent flex items-center gap-1.5 font-sans">
                <StatValue loading={loading}>
                  {data ? (
                    <>
                      {rating.format(data.ocena)}
                      <Star aria-hidden size={24} className="fill-current" />
                    </>
                  ) : (
                    dash
                  )}
                </StatValue>
              </dd>
              <dt className="text-body-ui text-white/80">ocena użytkowników</dt>
            </div>
          </dl>
        </div>
        <div className="rounded-map overflow-hidden">
          <MapPreview className="h-72 md:h-[440px]" />
        </div>
      </div>
    </section>
  )
}

function HowItWorks() {
  return (
    <section id="jak-to-dziala" aria-labelledby="jak-to-dziala-heading" className="py-16">
      <div className="mx-auto max-w-7xl px-4 md:px-8">
        <h2 id="jak-to-dziala-heading" className="text-h2 text-brand">
          Jak to działa?
        </h2>
        <ol className="mt-8 grid gap-6 md:grid-cols-3">
          {STEPS.map((step, i) => (
            <li
              key={step.title}
              className="rounded-card border-line flex flex-col gap-3 border p-7"
            >
              <span
                aria-hidden
                className="bg-warning-bg text-brand flex size-[52px] items-center justify-center rounded-full"
              >
                {step.icon}
              </span>
              <p className="text-label text-accent tracking-widest uppercase">Krok {i + 1}</p>
              <h3 className="text-h3 text-ink">{step.title}</h3>
              <p className="text-body-ui text-muted">{step.text}</p>
            </li>
          ))}
        </ol>
      </div>
    </section>
  )
}

function MapSection() {
  return (
    <section aria-labelledby="mapa-heading" className="py-16">
      <div className="mx-auto grid max-w-7xl items-center gap-10 px-4 md:px-8 lg:grid-cols-[440px_1fr]">
        <div className="flex flex-col items-start gap-5">
          <h2 id="mapa-heading" className="text-h2 text-brand">
            Mapa dostępnych hulajnóg
          </h2>
          <p className="text-body-ui text-muted">
            Poglądowy podgląd floty w mieście. Zaloguj się, aby zobaczyć szczegóły pojazdu i go
            wypożyczyć.
          </p>
          <MapLegend className="w-56" />
          <Button as={Link} to="/mapa">
            Otwórz pełną mapę
          </Button>
        </div>
        <div className="rounded-map overflow-hidden">
          <MapPreview className="h-80 md:h-[400px]" />
        </div>
      </div>
    </section>
  )
}

function Faq() {
  return (
    <section id="faq" aria-labelledby="faq-heading" className="bg-surface py-16">
      <div className="mx-auto max-w-7xl px-4 md:px-8">
        <h2 id="faq-heading" className="text-h2 text-brand">
          Najczęstsze pytania
        </h2>
        <Accordion
          className="mt-8"
          items={HOME_FAQ.map((q) => ({ id: q.id, title: q.pytanie, content: q.odpowiedz }))}
        />
      </div>
    </section>
  )
}

export function HomePage() {
  return (
    <>
      <Hero />
      <HowItWorks />
      <PricingSection />
      <MapSection />
      <Faq />
    </>
  )
}
