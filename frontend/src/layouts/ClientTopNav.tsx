import clsx from 'clsx'
import { NavLink } from 'react-router-dom'
import { Logo } from '../components/ui'
import { AccountMenu } from './AccountMenu'
import type { TabLink } from './BottomTabs'

/** Desktop navigation of the client area (≥ lg): logo, the same tabs as the bottom bar, account menu. */
export function ClientTopNav({ tabs }: { tabs: TabLink[] }) {
  return (
    <header className="border-line sticky top-0 z-20 h-16 border-b bg-white">
      <div className="mx-auto flex h-full max-w-7xl items-center gap-6 px-8">
        <Logo className="h-6" />
        <nav aria-label="Nawigacja klienta" className="flex items-center gap-1">
          {tabs.map(({ to, label, icon: Icon, end }) => (
            <NavLink
              key={to}
              to={to}
              end={end}
              className={({ isActive }) =>
                clsx(
                  'text-body-ui rounded-btn flex items-center gap-2 px-3 py-2 font-semibold',
                  isActive ? 'bg-surface text-brand' : 'text-ink hover:bg-surface',
                )
              }
            >
              <Icon aria-hidden size={18} />
              {label}
            </NavLink>
          ))}
        </nav>
        <div className="ml-auto">
          <AccountMenu variant="compact" />
        </div>
      </div>
    </header>
  )
}
