import { HelpCircle, Mail, MapPin, Phone, Shield } from 'lucide-react'
import { useEffect } from 'react'
import type { ReactNode } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { Accordion } from '../../components/ui'
import { ContactForm } from './ContactForm'
import { FAQ_TOPICS } from './faq'
import { TERMS } from './terms'

const SECTIONS = ['faq', 'regulamin', 'kontakt'] as const
type SectionId = (typeof SECTIONS)[number]

const CHIPS: { id: SectionId; label: string; icon: ReactNode }[] = [
  { id: 'faq', label: 'FAQ', icon: <HelpCircle aria-hidden size={16} /> },
  { id: 'regulamin', label: 'Regulamin', icon: <Shield aria-hidden size={16} /> },
  { id: 'kontakt', label: 'Kontakt', icon: <Mail aria-hidden size={16} /> },
]

const CONTACT_ROWS: { icon: ReactNode; text: string; href?: string }[] = [
  {
    icon: <Mail aria-hidden size={18} />,
    text: 'kontakt@scootify.pl',
    href: 'mailto:kontakt@scootify.pl',
  },
  {
    icon: <Phone aria-hidden size={18} />,
    text: '+48 123 456 789 (24/7)',
    href: 'tel:+48123456789',
  },
  { icon: <MapPin aria-hidden size={18} />, text: 'ul. Elektryczna 12, 30-001 Kraków' },
]

const SECTION_CLASS = 'scroll-mt-24'

/**
 * Scrolls to the section named by the URL hash (`#faq`, `#regulamin`, `#kontakt`) on mount and on every
 * navigation to a hash link (also a repeated click on the same one – `location.key` changes).
 */
function useScrollToHash(): SectionId | undefined {
  const { hash, key } = useLocation()
  const section = SECTIONS.find((id) => `#${id}` === hash)
  useEffect(() => {
    if (section) document.getElementById(section)?.scrollIntoView?.({ block: 'start' })
  }, [section, key])
  return section
}

/** `/pomoc` – help center: FAQ by topic, Regulamin and the contact form on one page with anchored sections. */
export function HelpPage() {
  const section = useScrollToHash()
  const { key } = useLocation()
  // Remounting on navigation re-applies `defaultOpenId`, so a hash link always opens its target.
  const firstQuestion = FAQ_TOPICS[0].pytania[0].id

  return (
    <>
      <section className="bg-surface">
        <div className="mx-auto max-w-7xl px-4 py-12 md:px-8">
          <h1 className="text-h1 text-brand">Centrum pomocy</h1>
          <p className="text-body text-muted mt-3">
            Odpowiedzi na pytania, regulamin usługi i dane kontaktowe firmy.
          </p>
          <nav aria-label="Sekcje pomocy" className="mt-6 flex flex-wrap gap-2">
            {CHIPS.map(({ id, label, icon }) => (
              <Link
                key={id}
                to={{ hash: id }}
                className="text-body-ui border-line text-ink hover:bg-surface inline-flex h-9 items-center gap-1.5 rounded-full border bg-white px-4 font-medium"
              >
                {icon}
                {label}
              </Link>
            ))}
          </nav>
        </div>
      </section>

      <div className="mx-auto grid max-w-7xl items-start gap-8 px-4 py-12 md:px-8 lg:grid-cols-[1fr_440px]">
        <div className="flex min-w-0 flex-col gap-12">
          <section id="faq" aria-labelledby="faq-heading" className={SECTION_CLASS}>
            <h2 id="faq-heading" className="text-h2 text-brand">
              Najczęstsze pytania
            </h2>
            <div className="mt-6 flex flex-col gap-8">
              {FAQ_TOPICS.map((topic, i) => (
                <div key={topic.id}>
                  <p className="text-ui text-ink mb-1">{topic.tytul}</p>
                  <Accordion
                    key={`${topic.id}-${section === 'faq' ? key : ''}`}
                    defaultOpenId={
                      i === 0 && (!section || section === 'faq') ? firstQuestion : undefined
                    }
                    items={topic.pytania.map((q) => ({
                      id: q.id,
                      title: q.pytanie,
                      content: q.odpowiedz,
                    }))}
                  />
                </div>
              ))}
            </div>
          </section>

          <section
            id="regulamin"
            aria-labelledby="regulamin-heading"
            className={`${SECTION_CLASS} rounded-card bg-surface p-6`}
          >
            <h2 id="regulamin-heading" className="text-h2 text-brand">
              Regulamin usługi
            </h2>
            <Accordion
              key={section === 'regulamin' ? key : 'regulamin'}
              className="mt-4"
              defaultOpenId={section === 'regulamin' ? TERMS[0].id : undefined}
              items={TERMS.map((t) => ({
                id: t.id,
                title: t.tytul,
                content: (
                  <ol className="text-body-ui text-ink flex list-decimal flex-col gap-2 pl-5">
                    {t.punkty.map((p) => (
                      <li key={p}>{p}</li>
                    ))}
                  </ol>
                ),
              }))}
            />
          </section>
        </div>

        <section
          id="kontakt"
          aria-labelledby="kontakt-heading"
          className={`${SECTION_CLASS} rounded-card border-line border bg-white p-6 md:p-8`}
        >
          <h2 id="kontakt-heading" className="text-h2 text-brand">
            Kontakt
          </h2>
          <ul className="mt-5 flex flex-col gap-4">
            {CONTACT_ROWS.map(({ icon, text, href }) => (
              <li key={text} className="text-body-ui text-ink flex items-center gap-3">
                <span className="bg-warning-bg text-brand flex size-9 shrink-0 items-center justify-center rounded-full">
                  {icon}
                </span>
                {href ? (
                  <a href={href} className="hover:text-brand">
                    {text}
                  </a>
                ) : (
                  text
                )}
              </li>
            ))}
          </ul>
          <hr className="border-line my-6" />
          <h3 className="text-ui text-ink mb-4">Napisz do nas</h3>
          <ContactForm />
        </section>
      </div>
    </>
  )
}
