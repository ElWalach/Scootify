import { ApiError } from '../../../api/client'
import { useDeleteScooter } from '../../../api/admin/fleet'
import type { AdminScooter } from '../../../api/admin/fleet'
import { Button, Modal } from '../../../components/ui'

/** Destructive action: same look as the "Usuń pojazd" strip of the design, filled on the confirm step. */
export const DANGER_BUTTON =
  'rounded-btn bg-danger-fg text-body-ui inline-flex h-11 items-center justify-center px-5 font-semibold text-white hover:opacity-90 disabled:cursor-not-allowed disabled:opacity-60'

type Props = {
  /** The scooter to delete, `null` when the dialog is closed. */
  scooter: AdminScooter | null
  onClose: () => void
  onDeleted: (scooter: AdminScooter) => void
}

/** Confirm step of `DELETE /api/admin/scooters/{id}`. A 409 keeps the dialog open and shows why (`komunikat`). */
export function DeleteScooterDialog({ scooter, onClose, onDeleted }: Props) {
  const remove = useDeleteScooter()
  const close = () => {
    remove.reset()
    onClose()
  }
  const error =
    remove.error instanceof ApiError
      ? remove.error.komunikat
      : remove.error
        ? 'Nie udało się usunąć hulajnogi. Spróbuj ponownie.'
        : undefined

  return (
    <Modal
      open={scooter !== null}
      onClose={close}
      title={`Usunąć hulajnogę ${scooter?.kodQr ?? ''}?`}
    >
      <div className="flex flex-col gap-5">
        <p className="text-body-ui text-ink">
          Hulajnoga zostanie trwale usunięta z systemu. Tej operacji nie można cofnąć.
        </p>
        {error && (
          <p
            role="alert"
            className="rounded-btn bg-danger-bg text-body-ui text-danger-fg px-4 py-3"
          >
            {error}
          </p>
        )}
        <div className="flex justify-end gap-3">
          <Button variant="outline" onClick={close}>
            Anuluj
          </Button>
          <button
            type="button"
            className={DANGER_BUTTON}
            disabled={remove.isPending}
            onClick={() =>
              scooter &&
              remove.mutate(scooter.id, {
                onSuccess: () => {
                  onDeleted(scooter)
                  close()
                },
              })
            }
          >
            Usuń
          </button>
        </div>
      </div>
    </Modal>
  )
}
