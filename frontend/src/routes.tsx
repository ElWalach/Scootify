import { createBrowserRouter } from 'react-router-dom'
import type { RouteObject } from 'react-router-dom'
import { Suspense, lazy } from 'react'
import type { ComponentType, ReactNode } from 'react'
import type { Rola } from './api/types'
import { Placeholder } from './components/Placeholder'
import { RequireRole } from './components/RequireRole'
import { Spinner } from './components/ui'
import { LoginPage, RegisterPage } from './features/auth'
import { AdminLayout } from './layouts/AdminLayout'
import { ClientLayout } from './layouts/ClientLayout'
import { PublicLayout } from './layouts/PublicLayout'
import { ServiceLayout } from './layouts/ServiceLayout'
import { GuestMapPage } from './features/guest/GuestMapPage'
import { HelpPage } from './features/guest/HelpPage'
import { HomePage } from './features/guest/HomePage'
import { PricingPage } from './features/guest/PricingPage'
import { NotFound } from './pages/NotFound'

/**
 * One line per screen: `[path, title, element?]`. `path` is relative to the layout prefix (`''` = index).
 * Without `element` the screen renders a "Wkrótce" placeholder. Feature tickets wire their page by adding the
 * element to THEIR line only – this keeps parallel PRs from conflicting in this file.
 */
type Screen = readonly [path: string, title: string, element?: ReactNode]

/**
 * Lazy page for a screen line: `['portfel', 'Portfel', page(() => import('./features/client/WalletPage'))]`.
 * The module must `export default` the page component. Using it means a feature PR adds NO import line here
 * (parallel PRs kept conflicting on imports) and each page becomes its own chunk.
 */
export function page(load: () => Promise<{ default: ComponentType }>): ReactNode {
  const Page = lazy(load)
  return (
    <Suspense
      fallback={
        <div className="flex min-h-[50vh] items-center justify-center">
          <Spinner size={32} />
        </div>
      }
    >
      <Page />
    </Suspense>
  )
}

const PUBLIC: Screen[] = [
  ['', 'Strona główna', <HomePage />],
  ['cennik', 'Cennik', <PricingPage />],
  ['mapa', 'Mapa poglądowa', <GuestMapPage />],
  ['pomoc', 'Pomoc', <HelpPage />],
  ['logowanie', 'Logowanie', <LoginPage />],
  ['rejestracja', 'Rejestracja', <RegisterPage />],
]

const CLIENT: Screen[] = [
  ['', 'Mapa', page(() => import('./features/client/ClientMapPage'))],
  ['hulajnoga/:id', 'Szczegóły hulajnogi'],
  ['odblokuj', 'Odblokuj hulajnogę', page(() => import('./features/client/UnlockByCodePage'))],
  ['odblokuj/:id', 'Odblokowywanie', page(() => import('./features/client/UnlockPage'))],
  ['przejazd', 'Aktywny przejazd', page(() => import('./features/client/ActiveRidePage'))],
  [
    'przejazd/:id/podsumowanie',
    'Podsumowanie przejazdu',
    page(() => import('./features/client/RideSummaryPage')),
  ],
  ['przejazdy', 'Historia przejazdów', page(() => import('./features/client/RideHistoryPage'))],
  ['portfel', 'Portfel', page(() => import('./features/client/WalletPage'))],
  ['profil', 'Profil', page(() => import('./features/client/ProfilePage'))],
  ['zglos-usterke', 'Zgłoś usterkę', page(() => import('./features/client/ReportFaultPage'))],
  ['zgloszenia', 'Moje zgłoszenia', page(() => import('./features/client/MyReportsPage'))],
]

const SERVICE: Screen[] = [
  ['', 'Mapa operacyjna', page(() => import('./features/service/OpsMapPage'))],
  ['zadania', 'Lista zadań', page(() => import('./features/service/TasksPage'))],
  ['skanuj', 'Skaner QR', page(() => import('./features/service/ScannerPage'))],
  ['naprawy', 'Naprawy', page(() => import('./features/service/RepairsPage'))],
  [
    'naprawy/:id',
    'Diagnostyka i naprawa',
    page(() => import('./features/service/RepairDetailPage')),
  ],
  ['relokacja/:id', 'Relokacja', page(() => import('./features/service/RelocationPage'))],
]

const ADMIN: Screen[] = [
  ['', 'Dashboard', page(() => import('./features/admin/DashboardPage'))],
  ['flota', 'Flota', page(() => import('./features/admin/FleetPage'))],
  ['flota/nowa', 'Nowa hulajnoga', page(() => import('./features/admin/ScooterFormPage'))],
  ['flota/:id', 'Edycja hulajnogi', page(() => import('./features/admin/ScooterFormPage'))],
  ['wypozyczenia', 'Wypożyczenia', page(() => import('./features/admin/RentalsPage'))],
  ['zgloszenia', 'Zgłoszenia awarii', page(() => import('./features/admin/ReportsBoardPage'))],
  ['uzytkownicy', 'Użytkownicy', page(() => import('./features/admin/UsersPage'))],
  ['cennik', 'Cennik i usługi', page(() => import('./features/admin/PricingZonesPage'))],
  ['ustawienia', 'Ustawienia', page(() => import('./features/admin/SettingsPage'))],
]

const children = (screens: Screen[]): RouteObject[] =>
  screens.map(([path, title, element]) => {
    const el = element ?? <Placeholder title={title} />
    return path === '' ? { index: true, element: el } : { path, element: el }
  })

const guarded = (roles: Rola[], layout: React.ReactNode) => (
  <RequireRole roles={roles}>{layout}</RequireRole>
)

export const routes: RouteObject[] = [
  {
    path: '/',
    element: <PublicLayout />,
    children: children(PUBLIC),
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
