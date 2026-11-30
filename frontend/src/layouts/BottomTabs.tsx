import clsx from 'clsx'
import type { LucideIcon } from 'lucide-react'
import { NavLink } from 'react-router-dom'

export type TabLink = { to: string; label: string; icon: LucideIcon; end?: boolean }

type BottomTabsProps = { label: string; tabs: TabLink[]; dark?: boolean }

/** Mobile bottom navigation shared by the client (white) and service (dark) layouts. */
export function BottomTabs({ label, tabs, dark }: BottomTabsProps) {
  return (
    <nav
      aria-label={label}
      className={clsx(
        'sticky bottom-0 z-10 grid border-t',
        dark ? 'bg-ink border-white/10' : 'border-line bg-white',
      )}
      style={{ gridTemplateColumns: `repeat(${tabs.length}, minmax(0, 1fr))` }}
    >
      {tabs.map(({ to, label: text, icon: Icon, end }) => (
        <NavLink
          key={to}
          to={to}
          end={end}
          className={({ isActive }) =>
            clsx(
              'text-label flex flex-col items-center gap-1 py-2.5',
              isActive
                ? dark
                  ? 'text-accent'
                  : 'text-brand'
                : dark
                  ? 'text-line hover:text-white'
                  : 'text-muted hover:text-ink',
            )
          }
        >
          <Icon aria-hidden size={22} />
          {text}
        </NavLink>
      ))}
    </nav>
  )
}
