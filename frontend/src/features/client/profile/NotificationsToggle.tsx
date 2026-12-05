import clsx from 'clsx'
import { Bell } from 'lucide-react'
import { useId } from 'react'
import type { ReactNode } from 'react'
import { useProfile, useUpdateProfile } from '../../../api/account'
import { Button } from '../../../components/ui'

/**
 * "Powiadomienia" switch. The saved state comes from `GET /api/me` (`useProfile`); the switch shows nothing until that
 * has loaded, so a stale default can never be displayed. Saving calls `PATCH /api/me` `{ powiadomienia }`: the switch
 * shows the requested state while saving and the saved state again if the save fails.
 */
export function NotificationsToggle() {
  const profile = useProfile()
  const update = useUpdateProfile()
  const labelId = useId()
  const errorId = useId()

  const shell = (children: ReactNode) => (
    <div className="rounded-card border-line flex flex-col gap-2 border bg-white p-4">
      <div className="flex items-center gap-3">
        <span aria-hidden className="text-brand">
          <Bell size={20} />
        </span>
        <span id={labelId} className="text-ui text-ink flex-1">
          Powiadomienia
        </span>
        {children}
      </div>
    </div>
  )

  if (profile.isPending) {
    return shell(
      <span
        aria-busy="true"
        className="bg-line relative inline-flex h-6 w-11 shrink-0 rounded-full opacity-60"
      >
        <span className="sr-only">Ładowanie ustawienia powiadomień</span>
      </span>,
    )
  }

  if (profile.isError || !profile.data) {
    return (
      <div className="rounded-card border-line flex flex-col gap-2 border bg-white p-4">
        <div className="flex items-center gap-3">
          <span aria-hidden className="text-brand">
            <Bell size={20} />
          </span>
          <span className="text-ui text-ink flex-1">Powiadomienia</span>
        </div>
        <p role="alert" className="text-label text-danger-fg">
          Nie udało się pobrać ustawienia powiadomień.
        </p>
        <Button variant="outline" size="sm" onClick={() => profile.refetch()}>
          Spróbuj ponownie
        </Button>
      </div>
    )
  }

  const saved = profile.data.powiadomienia
  const checked = update.isPending ? (update.variables?.powiadomienia ?? saved) : saved

  return (
    <div className="rounded-card border-line flex flex-col gap-2 border bg-white p-4">
      <div className="flex items-center gap-3">
        <span aria-hidden className="text-brand">
          <Bell size={20} />
        </span>
        <span id={labelId} className="text-ui text-ink flex-1">
          Powiadomienia
        </span>
        <button
          type="button"
          role="switch"
          aria-checked={checked}
          aria-labelledby={labelId}
          aria-describedby={update.isError ? errorId : undefined}
          disabled={update.isPending}
          onClick={() => update.mutate({ powiadomienia: !checked })}
          className={clsx(
            'relative inline-flex h-6 w-11 shrink-0 cursor-pointer items-center rounded-full transition-colors disabled:cursor-wait',
            checked ? 'bg-brand' : 'bg-line',
          )}
        >
          <span
            aria-hidden
            className={clsx(
              'size-5 rounded-full bg-white shadow transition-transform',
              checked ? 'translate-x-5' : 'translate-x-0.5',
            )}
          />
        </button>
      </div>
      {update.isError && (
        <p id={errorId} role="alert" className="text-label text-danger-fg">
          Nie udało się zapisać ustawienia. Spróbuj ponownie.
        </p>
      )}
    </div>
  )
}
