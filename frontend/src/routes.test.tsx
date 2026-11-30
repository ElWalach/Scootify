import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import type { Rola } from './api/types'
import { accountHandlers } from './test/fixtures/account'
import { loggedInAs } from './test/fixtures/auth'
import { catalogHandlers } from './test/fixtures/catalog'
import { renderApp } from './test/render'
import { server } from './test/server'

vi.mock('react-leaflet', () => import('./test/mockReactLeaflet'))

const SCREENS: [path: string, heading: string][] = [
  ['/app', 'Mapa'],
  ['/app/hulajnoga/12', 'Szczegóły hulajnogi'],
  ['/app/odblokuj/12', 'Odblokowywanie'],
  ['/app/przejazd', 'Aktywny przejazd'],
  ['/app/przejazdy', 'Historia przejazdów'],
  ['/app/profil', 'Profil'],
  ['/app/zglos-usterke', 'Zgłoś usterkę'],
  ['/app/zgloszenia', 'Moje zgłoszenia'],
  ['/serwis', 'Mapa operacyjna'],
  ['/serwis/zadania', 'Lista zadań'],
  ['/serwis/skanuj', 'Skaner QR'],
  ['/serwis/naprawy', 'Naprawy'],
  ['/serwis/naprawy/7', 'Diagnostyka i naprawa'],
  ['/admin', 'Dashboard'],
  ['/admin/flota', 'Flota'],
  ['/admin/flota/3', 'Edycja hulajnogi'],
  ['/admin/wypozyczenia', 'Wypożyczenia'],
  ['/admin/zgloszenia', 'Zgłoszenia awarii'],
  ['/admin/uzytkownicy', 'Użytkownicy'],
  ['/admin/cennik', 'Cennik i usługi'],
  ['/admin/ustawienia', 'Ustawienia'],
]

describe('routes', () => {
  // Admin may open /admin and /serwis; /app is client-only (guard tests live in features/auth).
  const roleFor = (path: string): Rola =>
    path.startsWith('/app') ? 'klient' : path.startsWith('/serwis') ? 'serwisant' : 'administrator'

  it.each(SCREENS)('%s renders the "%s" placeholder', async (path, heading) => {
    server.use(...loggedInAs(roleFor(path)))
    renderApp(path)
    expect(await screen.findByRole('heading', { level: 1, name: heading })).toBeInTheDocument()
    expect(screen.getByText('Wkrótce')).toBeInTheDocument()
  })

  it('renders the guest home page at /', () => {
    server.use(...catalogHandlers)
    renderApp('/')
    expect(
      screen.getByRole('heading', { level: 1, name: 'Zarządzaj flotą. Jedź dalej.' }),
    ).toBeInTheDocument()
  })

  it.each([
    ['/logowanie', 'Witaj ponownie'],
    ['/rejestracja', 'Załóż konto'],
  ])('%s renders the real auth page', async (path, heading) => {
    renderApp(path)
    expect(await screen.findByRole('heading', { level: 1, name: heading })).toBeVisible()
  })

  it('renders the 404 page for unknown paths, also inside layout prefixes', () => {
    renderApp('/nie-ma-takiej-strony')
    expect(screen.getByRole('heading', { name: 'Nie znaleziono strony' })).toBeInTheDocument()
  })

  it('renders 404 for unknown paths under /admin without the sidebar', async () => {
    renderApp('/admin/nic')
    expect(
      await screen.findByRole('heading', { name: 'Nie znaleziono strony' }),
    ).toBeInTheDocument()
    expect(screen.queryByRole('navigation', { name: 'Nawigacja administratora' })).toBeNull()
  })

  it('offers a way back from the 404 page', async () => {
    server.use(...catalogHandlers)
    renderApp('/xyz')
    await userEvent.click(screen.getByRole('link', { name: 'Wróć na stronę główną' }))
    expect(screen.getByRole('heading', { level: 1, name: /Zarządzaj flotą/ })).toBeInTheDocument()
  })
})

describe('PublicLayout', () => {
  it('links the top bar and footer, and navigates', async () => {
    renderApp('/')
    const bar = screen.getByRole('navigation', { name: 'Menu główne' })
    expect(within(bar).getByRole('link', { name: 'Jak to działa' })).toHaveAttribute(
      'href',
      '/#jak-to-dziala',
    )
    expect(within(bar).getByRole('link', { name: 'FAQ' })).toHaveAttribute('href', '/pomoc#faq')
    expect(within(bar).getByRole('link', { name: 'Kontakt' })).toHaveAttribute(
      'href',
      '/pomoc#kontakt',
    )
    expect(await screen.findByRole('link', { name: 'Zaloguj się' })).toHaveAttribute(
      'href',
      '/logowanie',
    )
    expect(screen.getByRole('link', { name: 'Załóż konto' })).toHaveAttribute(
      'href',
      '/rejestracja',
    )

    await userEvent.click(within(bar).getByRole('link', { name: 'Cennik' }))
    expect(screen.getByRole('heading', { level: 1, name: 'Cennik' })).toBeInTheDocument()
    expect(within(bar).getByRole('link', { name: 'Cennik' })).toHaveAttribute(
      'aria-current',
      'page',
    )

    const footer = screen.getByRole('contentinfo')
    expect(within(footer).getByText('kontakt@scootify.pl')).toBeInTheDocument()
    await userEvent.click(within(footer).getByRole('link', { name: 'Mapa' }))
    expect(screen.getByRole('heading', { level: 1, name: 'Mapa hulajnóg' })).toBeInTheDocument()
  })

  it('toggles the mobile menu and closes it after navigating', async () => {
    renderApp('/')
    const toggle = await screen.findByRole('button', { name: 'Otwórz menu' })
    expect(toggle).toHaveAttribute('aria-expanded', 'false')
    expect(screen.queryByRole('navigation', { name: 'Menu mobilne' })).toBeNull()

    await userEvent.click(toggle)
    const menu = screen.getByRole('navigation', { name: 'Menu mobilne' })
    expect(screen.getByRole('button', { name: 'Zamknij menu' })).toHaveAttribute(
      'aria-expanded',
      'true',
    )

    await userEvent.click(within(menu).getByRole('link', { name: 'Mapa' }))
    expect(screen.queryByRole('navigation', { name: 'Menu mobilne' })).toBeNull()
    expect(screen.getByRole('heading', { level: 1, name: 'Mapa hulajnóg' })).toBeInTheDocument()
  })
})

describe.each([
  [
    'ClientLayout',
    '/app',
    'Nawigacja klienta',
    ['Przejazdy', 'Portfel', 'Profil'],
    ['Historia przejazdów', 'Portfel', 'Profil'],
  ],
  [
    'ServiceLayout',
    '/serwis',
    'Nawigacja serwisanta',
    ['Zadania', 'Skanuj', 'Naprawy'],
    ['Lista zadań', 'Skaner QR', 'Naprawy'],
  ],
  [
    'AdminLayout',
    '/admin',
    'Nawigacja administratora',
    ['Flota', 'Wypożyczenia', 'Zgłoszenia', 'Użytkownicy', 'Cennik i usługi', 'Ustawienia'],
    ['Flota', 'Wypożyczenia', 'Zgłoszenia awarii', 'Użytkownicy', 'Cennik i usługi', 'Ustawienia'],
  ],
] as const)('%s', (_name, start, navLabel, links, headings) => {
  it('navigates every link to its placeholder and marks the active one', async () => {
    server.use(
      ...loggedInAs(
        start === '/app' ? 'klient' : start === '/serwis' ? 'serwisant' : 'administrator',
      ),
      ...accountHandlers, // the wallet screen is real (lazy page)
      ...catalogHandlers,
    )
    renderApp(start)
    const nav = await screen.findByRole('navigation', { name: navLabel })
    for (const [i, link] of links.entries()) {
      await userEvent.click(within(nav).getByRole('link', { name: link }))
      expect(
        await screen.findByRole('heading', { level: 1, name: headings[i] }),
      ).toBeInTheDocument()
      expect(within(nav).getByRole('link', { name: link })).toHaveAttribute('aria-current', 'page')
      expect(
        within(nav)
          .getAllByRole('link')
          .filter((l) => l.hasAttribute('aria-current')),
      ).toHaveLength(1)
    }
  })
})

describe('PublicLayout – logged in', () => {
  it('shows "Moje konto" (to the role home) instead of login/register', async () => {
    server.use(...loggedInAs('serwisant'))
    renderApp('/cennik')
    expect(await screen.findByRole('link', { name: 'Moje konto' })).toHaveAttribute(
      'href',
      '/serwis',
    )
    expect(screen.queryByRole('link', { name: 'Zaloguj się' })).toBeNull()
    expect(screen.queryByRole('link', { name: 'Załóż konto' })).toBeNull()
  })
})
