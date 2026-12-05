import { useState } from 'react'
import type { UseFormRegister } from 'react-hook-form'
import { useChangeScooterStatus } from '../../../api/admin/fleet'
import type { AdminScooter } from '../../../api/admin/fleet'
import { ApiError } from '../../../api/client'
import { Button, StatusBadge, TextareaField } from '../../../components/ui'
import type { ScooterStatus } from '../../../components/ui'
import { SCOOTER_STATUS } from '../../../components/ui/Badge'
import { canSelectStatus } from './statusTransitions'
import type { ScooterFormValues } from './schema'

/** Design order. `zarezerwowana` is shown only for a scooter that is reserved right now. */
const ORDER: ScooterStatus[] = ['dostepna', 'w_uzyciu', 'w_serwisie', 'do_naladowania']
const GENERIC_ERROR = 'Nie udało się zmienić statusu. Spróbuj ponownie.'

type Props = {
  /** The stored scooter; `undefined` while creating (then the radios only set the initial status). */
  scooter?: AdminScooter
  register: UseFormRegister<ScooterFormValues>
  /** Status currently picked in the form. */
  selected: ScooterStatus
  error?: string
  /** Called after `PATCH …/status` succeeded, so the form reflects the stored status. */
  onChanged: (status: ScooterStatus) => void
}

/**
 * "Status pojazdu": radio cards limited to the allowed transitions. Changing an existing scooter's status is a
 * separate request (`PATCH …/status` with an optional note), not part of the form's `PUT`.
 */
export function StatusSection({ scooter, register, selected, error, onChanged }: Props) {
  const current = scooter?.status ?? null
  const change = useChangeScooterStatus(scooter?.id ?? 0)
  const [note, setNote] = useState('')
  const [changeError, setChangeError] = useState<string>()
  const [done, setDone] = useState(false)
  const pending = current !== null && selected !== current

  const applyChange = () => {
    setChangeError(undefined)
    setDone(false)
    change.mutate(
      { status: selected, notatka: note.trim() || undefined },
      {
        onSuccess: (updated) => {
          setNote('')
          setDone(true)
          onChanged(updated.status)
        },
        onError: (err) => setChangeError(err instanceof ApiError ? err.komunikat : GENERIC_ERROR),
      },
    )
  }

  return (
    <section aria-labelledby="status-heading" className="flex flex-col gap-4">
      <h2 id="status-heading" className="text-h3 text-ink">
        Status pojazdu
      </h2>
      <fieldset className="grid min-w-0 grid-cols-2 gap-3 sm:grid-cols-4">
        <legend className="sr-only">Status pojazdu</legend>
        {[...ORDER, ...(current === 'zarezerwowana' ? (['zarezerwowana'] as const) : [])].map(
          (status) => {
            const enabled = canSelectStatus(current, status)
            return (
              <label
                key={status}
                className="rounded-card border-line has-checked:border-brand has-checked:bg-surface has-focus-visible:outline-brand flex cursor-pointer items-center justify-center border bg-white px-3 py-3 has-focus-visible:outline-2 has-focus-visible:outline-offset-2 has-disabled:cursor-not-allowed has-disabled:opacity-50"
              >
                <input
                  type="radio"
                  value={status}
                  disabled={!enabled}
                  className="sr-only"
                  {...register('status')}
                />
                <StatusBadge status={status} />
              </label>
            )
          },
        )}
      </fieldset>
      {error && (
        <p role="alert" className="text-label text-danger-fg">
          {error}
        </p>
      )}

      {pending && (
        <div className="rounded-card bg-surface flex flex-col gap-3 p-4">
          <p className="text-body-ui text-ink">
            Zmiana statusu na „{SCOOTER_STATUS[selected].label}” zapisuje się od razu, bez „Zapisz
            zmiany”.
          </p>
          <TextareaField
            label="Notatka (opcjonalnie)"
            maxLength={500}
            value={note}
            onChange={(e) => setNote(e.target.value)}
          />
          {changeError && (
            <p role="alert" className="text-label text-danger-fg">
              {changeError}
            </p>
          )}
          <div>
            <Button variant="outline" size="sm" loading={change.isPending} onClick={applyChange}>
              Zmień status
            </Button>
          </div>
        </div>
      )}
      {done && (
        <p role="status" className="text-label text-success-fg">
          Status zmieniony.
        </p>
      )}
    </section>
  )
}
