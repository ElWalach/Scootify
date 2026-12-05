import clsx from 'clsx'
import { ListChecks, Map, ScanLine, Wrench } from 'lucide-react'
import type { RefObject } from 'react'
import { NavLink, Outlet } from 'react-router-dom'
import { useServiceSummary } from '../api/service/tasks'
import { Logo } from '../components/ui'
import { ShiftBar } from '../features/service/tasks/ShiftBar'
import { useIsDesktop } from '../features/service/useIsDesktop'
import { AccountMenu } from './AccountMenu'
import { BottomTabs, type TabLink } from './BottomTabs'
import { useFocusPageHeading } from './useFocusPageHeading'

const TABS: TabLink[] = [
  { to: '/serwis', label: 'Mapa', icon: Map, end: true },
  { to: '/serwis/zadania', label: 'Zadania', icon: ListChecks },
  { to: '/serwis/skanuj', label: 'Skanuj', icon: ScanLine },
  { to: '/serwis/naprawy', label: 'Naprawy', icon: Wrench },
]

/**
 * Field-operator area. Phone (< lg): a centred 480 px column with the account row, the screen and bottom tabs.
 * Desktop (≥ lg): a dark left sidebar (shift, navigation, account menu) and the screen beside it, with no phone strip.
 */
export function ServiceLayout() {
  const mainRef = useFocusPageHeading<HTMLElement>()
  const isDesktop = useIsDesktop()

  if (isDesktop) return <DesktopShell mainRef={mainRef} />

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

function DesktopShell({ mainRef }: { mainRef: RefObject<HTMLElement | null> }) {
  const summary = useServiceSummary()
  return (
    <div className="bg-surface min-h-dvh lg:flex">
      <aside className="bg-ink flex flex-col gap-6 px-4 py-6 text-white lg:sticky lg:top-0 lg:h-dvh lg:w-62 lg:shrink-0">
        <Logo variant="inverse" className="h-7 self-start" />
        {summary.data && <ShiftBar summary={summary.data} variant="sidebar" />}
        <nav aria-label="Nawigacja serwisanta" className="flex flex-col gap-1">
          {TABS.map(({ to, label, icon: Icon, end }) => (
            <NavLink
              key={to}
              to={to}
              end={end}
              className={({ isActive }) =>
                clsx(
                  'rounded-btn text-body-ui flex items-center gap-3 px-3 py-2.5 font-semibold',
                  isActive
                    ? 'text-accent bg-white/10'
                    : 'text-white/80 hover:bg-white/10 hover:text-white',
                )
              }
            >
              <Icon aria-hidden size={18} />
              {label}
            </NavLink>
          ))}
        </nav>
        <div className="mt-auto">
          <AccountMenu variant="sidebar" />
        </div>
      </aside>
      <main ref={mainRef} className="min-w-0 flex-1">
        <Outlet />
      </main>
    </div>
  )
}
