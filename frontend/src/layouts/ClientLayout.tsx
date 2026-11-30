import { Map, Receipt, User, Wallet } from 'lucide-react'
import { Outlet } from 'react-router-dom'
import { BottomTabs, type TabLink } from './BottomTabs'

const TABS: TabLink[] = [
  { to: '/app', label: 'Mapa', icon: Map, end: true },
  { to: '/app/przejazdy', label: 'Przejazdy', icon: Receipt },
  { to: '/app/portfel', label: 'Portfel', icon: Wallet },
  { to: '/app/profil', label: 'Profil', icon: User },
]

export function ClientLayout() {
  return (
    <div className="bg-surface min-h-dvh">
      <div className="mx-auto flex min-h-dvh max-w-[480px] flex-col bg-white">
        <main className="flex-1">
          <Outlet />
        </main>
        <BottomTabs label="Nawigacja klienta" tabs={TABS} />
      </div>
    </div>
  )
}
