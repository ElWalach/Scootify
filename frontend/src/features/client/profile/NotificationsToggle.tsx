import clsx from 'clsx'
import { Bell } from 'lucide-react'
import { useId } from 'react'
import { useUpdateProfile } from '../../../api/account'

/**
 * "Powiadomienia" switch – `PATCH /api/me` `{ powiadomienia }`. Shows the new state while saving and falls back to
 * the last saved state on error (the `me` cache only changes on success).
 */
export function NotificationsToggle({ enabled }: { enabled: boolean }) {
  const update = useUpdateProfile()
  const labelId = useId()
  const errorId = useId()
  const checked = update.isPending ? (update.variables?.powiadomienia ?? enabled) : enabled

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
