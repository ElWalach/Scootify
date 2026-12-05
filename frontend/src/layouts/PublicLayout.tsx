import clsx from 'clsx'
import { Menu, X } from 'lucide-react'
import { useState } from 'react'
import { Link, NavLink, Outlet } from 'react-router-dom'
import { useMe } from '../api/auth'
import { Button, Logo } from '../components/ui'
import { HOME_BY_ROLE } from '../features/auth/roles'
import { useFocusPageHeading } from './useFocusPageHeading'

type NavItem = { to: string; label: string; router?: boolean }

const NAV: NavItem[] = [
  { to: '/#jak-to-dziala', label: 'Jak to działa' },
  { to: '/cennik', label: 'Cennik', router: true },
  { to: '/mapa', label: 'Mapa', router: true },
  { to: '/pomoc#faq', label: 'FAQ' },
  { to: '/pomoc#kontakt', label: 'Kontakt' },
]

const FOOTER_COLUMNS: { title: string; links: { to: string; label: string }[] }[] = [
  {
    title: 'Usługa',
    links: [
      { to: '/#jak-to-dziala', label: 'Jak to działa' },
      { to: '/cennik', label: 'Cennik' },
      { to: '/mapa', label: 'Mapa' },
    ],
  },
  {
    title: 'Informacje',
    links: [
      { to: '/pomoc#regulamin', label: 'Regulamin' },
      { to: '/pomoc#faq', label: 'FAQ' },
      { to: '/pomoc#polityka-prywatnosci', label: 'Polityka prywatności' },
    ],
  },
]

const linkClass = 'text-body-ui text-ink hover:text-brand font-semibold'

function NavLinks({ onNavigate, className }: { onNavigate?: () => void; className?: string }) {
  return (
    <ul className={className}>
      {NAV.map(({ to, label, router }) => (
        <li key={to}>
          {router ? (
            <NavLink
              to={to}
              onClick={onNavigate}
              className={({ isActive }) => clsx(linkClass, isActive && 'text-brand')}
            >
              {label}
            </NavLink>
          ) : (
            <Link to={to} onClick={onNavigate} className={linkClass}>
              {label}
            </Link>
          )}
        </li>
      ))}
    </ul>
  )
}

/** "Moje konto" for logged-in users, login/register otherwise (nothing while `me` loads). */
function AccountActions({ onNavigate, mobile }: { onNavigate?: () => void; mobile?: boolean }) {
  const { data: me, isPending } = useMe()
  if (isPending) return null
  if (me) {
    return (
      <Button
        as={Link}
        to={HOME_BY_ROLE[me.rola]}
        size={mobile ? 'md' : 'sm'}
        onClick={onNavigate}
        fullWidth={mobile}
      >
        Moje konto
      </Button>
    )
  }
  return (
    <>
      <Button
        as={Link}
        to="/logowanie"
        variant="outline"
        size={mobile ? 'md' : 'sm'}
        onClick={onNavigate}
        fullWidth={mobile}
      >
        Zaloguj się
      </Button>
      <Button
        as={Link}
        to="/rejestracja"
        size={mobile ? 'md' : 'sm'}
        onClick={onNavigate}
        fullWidth={mobile}
      >
        Załóż konto
      </Button>
    </>
  )
}

export function PublicLayout() {
  const mainRef = useFocusPageHeading<HTMLElement>()
  const [open, setOpen] = useState(false)
  const close = () => setOpen(false)

  return (
    <div className="flex min-h-dvh flex-col">
      <header className="border-line sticky top-0 z-20 border-b bg-white">
        <div className="mx-auto flex h-16 max-w-7xl items-center gap-6 px-4 md:px-8">
          <Link to="/" onClick={close} aria-label="Scootify – strona główna">
            <Logo className="h-7" />
          </Link>
          <nav aria-label="Menu główne" className="hidden flex-1 md:block">
            <NavLinks className="flex items-center justify-center gap-8" />
          </nav>
          <div className="ml-auto hidden items-center gap-3 md:flex">
            <AccountActions />
          </div>
          <button
            type="button"
            aria-label={open ? 'Zamknij menu' : 'Otwórz menu'}
            aria-expanded={open}
            aria-controls="mobile-menu"
            onClick={() => setOpen((v) => !v)}
            className="text-ink hover:bg-surface rounded-btn ml-auto p-2 md:hidden"
          >
            {open ? <X aria-hidden /> : <Menu aria-hidden />}
          </button>
        </div>
        {open && (
          <nav
            id="mobile-menu"
            aria-label="Menu mobilne"
            className="border-line flex flex-col gap-4 border-t bg-white px-4 py-4 md:hidden"
          >
            <NavLinks onNavigate={close} className="flex flex-col gap-3" />
            <div className="flex flex-col gap-2">
              <AccountActions onNavigate={close} mobile />
            </div>
          </nav>
        )}
      </header>

      <main ref={mainRef} className="flex-1">
        <Outlet />
      </main>

      <footer className="bg-ink text-white">
        <div className="mx-auto grid max-w-7xl gap-10 px-4 py-14 md:grid-cols-[1.4fr_1fr_1fr_1fr] md:px-8">
          <div className="flex max-w-xs flex-col gap-3">
            <Logo variant="inverse" className="h-8 self-start" />
            <p className="text-body-ui text-line">
              Inteligentne zarządzanie flotą hulajnóg elektrycznych. Prosto. Efektywnie. Na
              przyszłość.
            </p>
          </div>
          {FOOTER_COLUMNS.map(({ title, links }) => (
            <nav key={title} aria-label={title}>
              <h2 className="text-body-ui mb-4 font-semibold">{title}</h2>
              <ul className="flex flex-col gap-3">
                {links.map(({ to, label }) => (
                  <li key={to}>
                    <Link to={to} className="text-body-ui text-line hover:text-white">
                      {label}
                    </Link>
                  </li>
                ))}
              </ul>
            </nav>
          ))}
          <div>
            <h2 className="text-body-ui mb-4 font-semibold">Kontakt</h2>
            <ul className="text-body-ui text-line flex flex-col gap-3">
              <li>
                <a href="mailto:kontakt@scootify.pl" className="hover:text-white">
                  kontakt@scootify.pl
                </a>
              </li>
              <li>
                <a href="tel:+48123456789" className="hover:text-white">
                  +48 123 456 789
                </a>
              </li>
              <li>ul. Elektryczna 12, Kraków</li>
            </ul>
          </div>
        </div>
      </footer>
    </div>
  )
}
