import clsx from 'clsx'
import { ChevronUp, LogOut, Settings } from 'lucide-react'
import { useEffect, useId, useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useLogout, useMe } from '../api/auth'
import type { Rola } from '../api/types'

export const ROLE_LABEL: Record<Rola, string> = {
  klient: 'Klient',
  serwisant: 'Serwisant',
  administrator: 'Administrator',
}

/** "Anna Admin" → "AA"; a single word gives one letter, an empty name gives "?". */
export function initialsOf(name: string): string {
  const words = name.trim().split(/\s+/).filter(Boolean)
  const letters = [words.at(0), words.length > 1 ? words.at(-1) : undefined]
  return letters.map((word) => word?.charAt(0).toUpperCase() ?? '').join('') || '?'
}

type AccountMenuProps = {
  /** `sidebar`: the admin card at the bottom of the sidebar. `compact`: an avatar button in a header row. */
  variant: 'sidebar' | 'compact'
  /** Adds a "Ustawienia" entry that links here. */
  settingsTo?: string
}

const SIZE = { sidebar: 'size-10', compact: 'size-9' } as const

/** Placeholder with the same text line boxes as the loaded account, so the layout does not jump. */
function AccountSkeleton({ variant }: { variant: AccountMenuProps['variant'] }) {
  return (
    <div
      aria-busy="true"
      className={clsx(
        'flex items-center gap-3',
        variant === 'sidebar' && 'bg-brand-2 w-full rounded-xl p-3',
      )}
    >
      <span
        aria-hidden
        className={clsx('shrink-0 animate-pulse rounded-full bg-white/20', SIZE[variant])}
      />
      {variant === 'sidebar' && (
        <span className="min-w-0 flex-1">
          <span className="sr-only">Ładowanie danych konta…</span>
          <span aria-hidden className="text-body-ui block">
            <span className="inline-block h-3.5 w-28 animate-pulse rounded bg-white/20 align-middle" />
          </span>
          <span aria-hidden className="text-label block">
            <span className="inline-block h-3 w-20 animate-pulse rounded bg-white/20 align-middle" />
          </span>
        </span>
      )}
      {variant === 'compact' && <span className="sr-only">Ładowanie danych konta…</span>}
    </div>
  )
}

/**
 * Logged-in user's avatar + menu (Ustawienia, Wyloguj się). Disclosure pattern: the trigger is a button with
 * `aria-expanded`; Escape and clicks outside close the menu, Escape returns focus to the trigger.
 */
export function AccountMenu({ variant, settingsTo }: AccountMenuProps) {
  const { data: me, isPending } = useMe()
  const logout = useLogout()
  const navigate = useNavigate()
  const [open, setOpen] = useState(false)
  const rootRef = useRef<HTMLDivElement>(null)
  const triggerRef = useRef<HTMLButtonElement>(null)
  const menuId = useId()

  useEffect(() => {
    if (!open) return
    const onPointerDown = (event: PointerEvent) => {
      if (event.target instanceof Node && !rootRef.current?.contains(event.target)) setOpen(false)
    }
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key !== 'Escape') return
      setOpen(false)
      if (rootRef.current?.contains(document.activeElement)) triggerRef.current?.focus()
    }
    document.addEventListener('pointerdown', onPointerDown)
    document.addEventListener('keydown', onKeyDown)
    return () => {
      document.removeEventListener('pointerdown', onPointerDown)
      document.removeEventListener('keydown', onKeyDown)
    }
  }, [open])

  if (isPending) return <AccountSkeleton variant={variant} />
  if (!me) return null

  const name = me.imieNazwisko ?? me.login
  const role = ROLE_LABEL[me.rola]
  const initials = initialsOf(name)

  // Leave the guarded area first: clearing the session makes `me` null and RequireRole would redirect to the
  // login page. The logout request still runs after this component unmounts (the hook's onSettled clears the cache).
  const onLogout = () => {
    setOpen(false)
    navigate('/', { replace: true })
    logout.mutate()
  }

  const isSidebar = variant === 'sidebar'

  return (
    <div ref={rootRef} className={clsx('relative', isSidebar && 'w-full')}>
      {isSidebar ? (
        <button
          ref={triggerRef}
          type="button"
          aria-expanded={open}
          aria-controls={menuId}
          onClick={() => setOpen((value) => !value)}
          className="bg-brand-2 hover:bg-brand-2/80 flex w-full items-center gap-3 rounded-xl p-3 text-left text-white transition-colors"
        >
          <span
            aria-hidden
            className="bg-accent text-brand text-ui flex size-10 shrink-0 items-center justify-center rounded-full"
          >
            {initials}
          </span>
          <span className="min-w-0 flex-1">
            <span className="text-body-ui block truncate font-semibold">{name}</span>
            <span className="text-label block truncate text-white/70">{role}</span>
          </span>
          <ChevronUp
            aria-hidden
            size={16}
            className={clsx('shrink-0 text-white/70 transition-transform', open && 'rotate-180')}
          />
        </button>
      ) : (
        <button
          ref={triggerRef}
          type="button"
          aria-label={`Menu konta: ${name}`}
          aria-expanded={open}
          aria-controls={menuId}
          onClick={() => setOpen((value) => !value)}
          className={clsx(
            'bg-accent text-brand text-ui flex shrink-0 items-center justify-center rounded-full',
            SIZE.compact,
          )}
        >
          <span aria-hidden>{initials}</span>
        </button>
      )}

      {open && (
        <div
          id={menuId}
          role="group"
          aria-label="Menu konta"
          className={clsx(
            'border-line text-ink rounded-card absolute z-30 flex flex-col gap-1 border bg-white p-2 shadow-lg',
            isSidebar ? 'right-0 bottom-full left-0 mb-2' : 'top-full right-0 mt-2 w-56',
          )}
        >
          {!isSidebar && (
            <div className="border-line mb-1 flex flex-col border-b px-3 pt-1 pb-2">
              <span className="text-body-ui font-semibold">{name}</span>
              <span className="text-label text-muted">{role}</span>
            </div>
          )}
          {settingsTo && (
            <Link
              to={settingsTo}
              onClick={() => setOpen(false)}
              className="text-body-ui hover:bg-surface rounded-btn flex items-center gap-3 px-3 py-2.5 font-semibold"
            >
              <Settings aria-hidden size={18} />
              Ustawienia
            </Link>
          )}
          <button
            type="button"
            onClick={onLogout}
            className="text-body-ui text-danger-fg hover:bg-danger-bg rounded-btn flex items-center gap-3 px-3 py-2.5 text-left font-semibold"
          >
            <LogOut aria-hidden size={18} />
            Wyloguj się
          </button>
        </div>
      )}
    </div>
  )
}
