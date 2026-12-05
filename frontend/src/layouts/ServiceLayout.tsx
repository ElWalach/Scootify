import { ListChecks, Map, ScanLine, Wrench } from 'lucide-react'
import { Outlet } from 'react-router-dom'
import { AccountMenu } from './AccountMenu'
import { BottomTabs, type TabLink } from './BottomTabs'
import { useFocusPageHeading } from './useFocusPageHeading'

const TABS: TabLink[] = [
  { to: '/serwis', label: 'Mapa', icon: Map, end: true },
  { to: '/serwis/zadania', label: 'Zadania', icon: ListChecks },
  { to: '/serwis/skanuj', label: 'Skanuj', icon: ScanLine },
  { to: '/serwis/naprawy', label: 'Naprawy', icon: Wrench },
]

export function ServiceLayout() {
  const mainRef = useFocusPageHeading<HTMLElement>()
  return (
    <div className="bg-surface min-h-dvh">
      <div className="mx-auto flex min-h-dvh max-w-[480px] flex-col bg-white">
        {/* The design has no header; this row only carries the account menu (logout) above every tab screen. */}
        <header className="flex h-12 shrink-0 items-center justify-end px-4">
          <AccountMenu variant="compact" />
        </header>
        <main ref={mainRef} className="flex-1">
          <Outlet />
        </main>
        <BottomTabs label="Nawigacja serwisanta" tabs={TABS} dark />
      </div>
    </div>
  )
}
