import { useState } from 'react'
import { useDeleteAdminUser, useUpdateAdminUser } from '../../../api/admin/users'
import { Button, Modal, SelectField } from '../../../components/ui'
import type { Rola } from '../../../api/types'
import { ROLE_LABEL, displayName, errorMessage } from './utils'
import type { UserAction } from './utils'

const ROLES: Rola[] = ['klient', 'serwisant', 'administrator']

type UserActionDialogProps = {
  action: UserAction
  onClose: () => void
  /** Called after a successful change with the notice to show; the parent closes the dialog. */
  onDone: (message: string) => void
}

/**
 * Confirmation dialog for the row actions: block / unblock, change role, delete. Mounted only while an action is
 * pending, so its form and mutation state start fresh each time. Errors from the API (e.g. 409 KONFLIKT) stay in
 * the dialog.
 */
export function UserActionDialog({ action, onClose, onDone }: UserActionDialogProps) {
  const { kind, user } = action
  const name = displayName(user)
  const update = useUpdateAdminUser()
  const remove = useDeleteAdminUser()
  const [rola, setRola] = useState<Rola>(user.rola)

  const pending = update.isPending || remove.isPending
  const error = update.error ?? remove.error

  const copy = COPY[kind](user, name)
  const unchangedRole = kind === 'role' && rola === user.rola

  const confirm = () => {
    if (kind === 'delete') {
      remove.mutate(user.id, { onSuccess: () => onDone(`Usunięto konto: ${name}.`) })
    } else if (kind === 'block') {
      const zablokowany = !user.zablokowany
      update.mutate(
        { id: user.id, body: { zablokowany } },
        {
          onSuccess: () =>
            onDone(zablokowany ? `Zablokowano konto: ${name}.` : `Odblokowano konto: ${name}.`),
        },
      )
    } else {
      update.mutate(
        { id: user.id, body: { rola } },
        { onSuccess: () => onDone(`Zmieniono rolę: ${name} na ${ROLE_LABEL[rola]}.`) },
      )
    }
  }

  return (
    <Modal open onClose={onClose} title={copy.title}>
      <div className="flex flex-col gap-4">
        {kind === 'role' ? (
          <>
            <p className="text-body-ui text-muted">
              Zmiana roli dla {name} zacznie działać przy jego następnym żądaniu.
            </p>
            <SelectField
              label="Nowa rola"
              value={rola}
              onChange={(e) => setRola(e.target.value as Rola)}
            >
              {ROLES.map((value) => (
                <option key={value} value={value}>
                  {ROLE_LABEL[value]}
                </option>
              ))}
            </SelectField>
          </>
        ) : (
          <p className="text-body-ui text-ink">{copy.body}</p>
        )}

        {error && (
          <p role="alert" className="text-body-ui text-danger-fg">
            {errorMessage(error)}
          </p>
        )}

        <div className="flex justify-end gap-3">
          <Button variant="outline" onClick={onClose}>
            Anuluj
          </Button>
          <Button
            variant={kind === 'delete' ? 'dark' : 'primary'}
            loading={pending}
            disabled={unchangedRole}
            onClick={confirm}
          >
            {copy.confirm}
          </Button>
        </div>
      </div>
    </Modal>
  )
}

const COPY: Record<
  UserAction['kind'],
  (user: UserAction['user'], name: string) => { title: string; body: string; confirm: string }
> = {
  block: (user, name) =>
    user.zablokowany
      ? {
          title: 'Odblokować konto?',
          body: `Użytkownik ${name} odzyska dostęp do konta.`,
          confirm: 'Odblokuj',
        }
      : {
          title: 'Zablokować konto?',
          body: `Użytkownik ${name} straci dostęp do aplikacji. Jego zarezerwowane hulajnogi zostaną zwolnione.`,
          confirm: 'Zablokuj',
        },
  role: () => ({ title: 'Zmień uprawnienia', body: '', confirm: 'Zapisz rolę' }),
  delete: (_user, name) => ({
    title: 'Usunąć konto?',
    body: `Konto ${name} zostanie trwale usunięte. Tej operacji nie można cofnąć.`,
    confirm: 'Usuń konto',
  }),
}
