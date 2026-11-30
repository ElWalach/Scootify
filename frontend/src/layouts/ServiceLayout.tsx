import { ListChecks, Map, ScanLine, Wrench } from 'lucide-react'
import { Outlet } from 'react-router-dom'
import { BottomTabs, type TabLink } from './BottomTabs'

const TABS: TabLink[] = [
  { to: '/serwis', label: 'Mapa', icon: Map, end: true },
  { to: '/serwis/zadania', label: 'Zadania', icon: ListChecks },
  { to: '/serwis/skanuj', label: 'Skanuj', icon: ScanLine },
  { to: '/serwis/naprawy', label: 'Naprawy', icon: Wrench },
]

export function ServiceLayout() {
  return (
    <div className="bg-surface min-h-dvh">
      <div className="mx-auto flex min-h-dvh max-w-[480px] flex-col bg-white">
        <main className="flex-1">
          <Outlet />
        </main>
        <BottomTabs label="Nawigacja serwisanta" tabs={TABS} dark />
      </div>
    </div>
  )
}
