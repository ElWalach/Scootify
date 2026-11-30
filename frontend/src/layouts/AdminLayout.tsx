import clsx from 'clsx'
import { Bike, LayoutDashboard, Receipt, Settings, TriangleAlert, Users, Tag } from 'lucide-react'
import type { LucideIcon } from 'lucide-react'
import { NavLink, Outlet } from 'react-router-dom'
import { Logo } from '../components/ui'

const ITEMS: { to: string; label: string; icon: LucideIcon; end?: boolean }[] = [
  { to: '/admin', label: 'Dashboard', icon: LayoutDashboard, end: true },
  { to: '/admin/flota', label: 'Flota', icon: Bike },
  { to: '/admin/wypozyczenia', label: 'Wypożyczenia', icon: Receipt },
  { to: '/admin/zgloszenia', label: 'Zgłoszenia', icon: TriangleAlert },
  { to: '/admin/uzytkownicy', label: 'Użytkownicy', icon: Users },
  { to: '/admin/cennik', label: 'Cennik i usługi', icon: Tag },
  { to: '/admin/ustawienia', label: 'Ustawienia', icon: Settings },
]

export function AdminLayout() {
  return (
    <div className="bg-surface min-h-dvh lg:flex">
      <aside className="bg-brand flex flex-col gap-6 px-4 py-6 text-white lg:sticky lg:top-0 lg:h-dvh lg:w-62 lg:shrink-0">
        <Logo variant="inverse" className="h-7 self-start" />
        <nav aria-label="Nawigacja administratora" className="flex flex-1 flex-col gap-1">
          {ITEMS.map(({ to, label, icon: Icon, end }) => (
            <NavLink
              key={to}
              to={to}
              end={end}
              className={({ isActive }) =>
                clsx(
                  'rounded-btn text-body-ui flex items-center gap-3 px-3 py-2.5 font-semibold',
                  isActive ? 'bg-brand-2 text-white' : 'hover:bg-brand-2/60 text-white/80',
                )
              }
            >
              <Icon aria-hidden size={18} />
              {label}
            </NavLink>
          ))}
        </nav>
        <div className="bg-brand-2 flex items-center gap-3 rounded-xl p-3">
          <span
            aria-hidden
            className="bg-accent text-brand text-ui flex size-10 items-center justify-center rounded-full"
          >
            A
          </span>
          <div>
            <p className="text-body-ui font-semibold">Administrator</p>
            <p className="text-label text-white/70">Panel zarządzania</p>
          </div>
        </div>
      </aside>
      <main className="min-w-0 flex-1 p-4 lg:p-8">
        <Outlet />
      </main>
    </div>
  )
}
