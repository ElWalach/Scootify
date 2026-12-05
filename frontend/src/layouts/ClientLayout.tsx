import { Map, Receipt, User, Wallet } from 'lucide-react'
import { Outlet } from 'react-router-dom'
import { LG_QUERY, useMediaQuery } from '../hooks/useMediaQuery'
import { BottomTabs, type TabLink } from './BottomTabs'
import { ClientTopNav } from './ClientTopNav'
import { useFocusPageHeading } from './useFocusPageHeading'

const TABS: TabLink[] = [
  { to: '/app', label: 'Mapa', icon: Map, end: true },
  { to: '/app/przejazdy', label: 'Przejazdy', icon: Receipt },
  { to: '/app/portfel', label: 'Portfel', icon: Wallet },
  { to: '/app/profil', label: 'Profil', icon: User },
]

/**
 * Phone column with bottom tabs below `lg`; full-width shell with a top bar from `lg` (no phone strip on a PC).
 * The same `<main>` and `Outlet` stay mounted, so a resize does not reset the page.
 */
export function ClientLayout() {
  const mainRef = useFocusPageHeading<HTMLElement>()
  const desktop = useMediaQuery(LG_QUERY)
  return (
    <div className="bg-surface min-h-dvh">
      <div className="lg:bg-surface mx-auto flex min-h-dvh max-w-[480px] flex-col bg-white lg:max-w-none">
        {desktop && <ClientTopNav tabs={TABS} />}
        <main ref={mainRef} className="flex-1">
          <Outlet />
        </main>
        {!desktop && <BottomTabs label="Nawigacja klienta" tabs={TABS} />}
      </div>
    </div>
  )
}
