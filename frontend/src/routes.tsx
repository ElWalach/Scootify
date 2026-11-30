import { createBrowserRouter } from 'react-router-dom'
import type { RouteObject } from 'react-router-dom'
import type { Rola } from './api/types'
import { Placeholder } from './components/Placeholder'
import { RequireRole } from './components/RequireRole'
import { AdminLayout } from './layouts/AdminLayout'
import { ClientLayout } from './layouts/ClientLayout'
import { PublicLayout } from './layouts/PublicLayout'
import { ServiceLayout } from './layouts/ServiceLayout'
import { HomePage } from './features/guest/HomePage'
import { NotFound } from './pages/NotFound'

/** `[path, title]` pairs; `path` is relative to the layout's prefix (`''` = index). */
type Screen = readonly [path: string, title: string]

const PUBLIC: Screen[] = [
  ['', 'Strona główna'],
  ['cennik', 'Cennik'],
  ['mapa', 'Mapa poglądowa'],
  ['pomoc', 'Pomoc'],
  ['logowanie', 'Logowanie'],
  ['rejestracja', 'Rejestracja'],
]

const CLIENT: Screen[] = [
  ['', 'Mapa'],
  ['hulajnoga/:id', 'Szczegóły hulajnogi'],
  ['odblokuj/:id', 'Odblokowywanie'],
  ['przejazd', 'Aktywny przejazd'],
  ['przejazdy', 'Historia przejazdów'],
  ['portfel', 'Portfel'],
  ['profil', 'Profil'],
  ['zglos-usterke', 'Zgłoś usterkę'],
  ['zgloszenia', 'Moje zgłoszenia'],
]

const SERVICE: Screen[] = [
  ['', 'Mapa operacyjna'],
  ['zadania', 'Lista zadań'],
  ['skanuj', 'Skaner QR'],
  ['naprawy', 'Naprawy'],
  ['naprawy/:id', 'Diagnostyka i naprawa'],
]

const ADMIN: Screen[] = [
  ['', 'Dashboard'],
  ['flota', 'Flota'],
  ['flota/:id', 'Edycja hulajnogi'],
  ['wypozyczenia', 'Wypożyczenia'],
  ['zgloszenia', 'Zgłoszenia awarii'],
  ['uzytkownicy', 'Użytkownicy'],
  ['cennik', 'Cennik i usługi'],
  ['ustawienia', 'Ustawienia'],
]

const children = (screens: Screen[]): RouteObject[] =>
  screens.map(([path, title]) =>
    path === ''
      ? { index: true, element: <Placeholder title={title} /> }
      : { path, element: <Placeholder title={title} /> },
  )

const guarded = (roles: Rola[], layout: React.ReactNode) => (
  <RequireRole roles={roles}>{layout}</RequireRole>
)

export const routes: RouteObject[] = [
  {
    path: '/',
    element: <PublicLayout />,
    children: [{ index: true, element: <HomePage /> }, ...children(PUBLIC).filter((r) => !r.index)],
  },
  {
    path: '/app',
    element: guarded(['klient'], <ClientLayout />),
    children: children(CLIENT),
  },
  {
    path: '/serwis',
    element: guarded(['serwisant', 'administrator'], <ServiceLayout />),
    children: children(SERVICE),
  },
  {
    path: '/admin',
    element: guarded(['administrator'], <AdminLayout />),
    children: children(ADMIN),
  },
  { path: '*', element: <NotFound /> },
]

export const createAppRouter = () =>
  createBrowserRouter(routes, { basename: import.meta.env.BASE_URL })
