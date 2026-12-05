import type { ReactNode } from 'react'
import { useAdminUser } from '../../../api/admin/users'
import type { AdminRideStatus, AdminUserDetail } from '../../../api/admin/users'
import { ErrorState, Modal, Spinner } from '../../../components/ui'
import { formatDateTime, formatPLN } from '../../../lib/format'
import { AccountStatusBadge, RoleBadge } from './UserBadges'
import { displayName, formatBalance, formatInt, initials } from './utils'

const RIDE_STATUS_LABEL: Record<AdminRideStatus, string> = {
  aktywny: 'Aktywny',
  wstrzymany: 'Wstrzymany',
  zakonczony: 'Zakończony',
  nieoplacony: 'Nieopłacony',
  anulowany: 'Anulowany',
}

type UserDetailDialogProps = { id: number; onClose: () => void }

/** Detail "drawer" of a user: profile, transaction totals and the last rides (docs/api.md `GET /api/admin/users/{id}`). */
export function UserDetailDialog({ id, onClose }: UserDetailDialogProps) {
  const detail = useAdminUser(id)
  return (
    <Modal open onClose={onClose} title="Szczegóły użytkownika">
      {detail.isPending && (
        <div className="flex justify-center py-12">
          <Spinner size={32} />
        </div>
      )}
      {detail.isError && (
        <ErrorState
          message="Nie udało się pobrać danych użytkownika."
          onRetry={() => detail.refetch()}
        />
      )}
      {detail.data && <DetailBody user={detail.data} />}
    </Modal>
  )
}

function DetailBody({ user }: { user: AdminUserDetail }) {
  const name = displayName(user)
  return (
    <div className="flex flex-col gap-5">
      <div className="flex items-center gap-3">
        <span
          aria-hidden
          className="bg-accent text-brand text-ui flex size-12 shrink-0 items-center justify-center rounded-full font-semibold"
        >
          {initials(user.imieNazwisko ?? user.login)}
        </span>
        <div className="min-w-0">
          <p className="text-h3 text-ink truncate">{name}</p>
          <p className="text-body-ui text-muted truncate">{user.email ?? user.login}</p>
        </div>
      </div>

      <dl className="grid grid-cols-2 gap-x-4 gap-y-3">
        <Field label="Rola">
          <RoleBadge rola={user.rola} />
        </Field>
        <Field label="Status">
          <AccountStatusBadge zablokowany={user.zablokowany} />
        </Field>
        <Field label="Telefon">{user.telefon ?? '—'}</Field>
        <Field label="Utworzono">{user.utworzono ? formatDateTime(user.utworzono) : '—'}</Field>
        <Field label="Saldo">{formatBalance(user.saldo)}</Field>
        <Field label="Przejazdy">{formatInt(user.liczbaPrzejazdow)}</Field>
        <Field label="Transakcje">
          {formatInt(user.transakcje.liczba)} · {formatPLN(user.transakcje.suma)}
        </Field>
        <Field label="Ostatnia transakcja">
          {user.transakcje.ostatnia ? formatDateTime(user.transakcje.ostatnia) : '—'}
        </Field>
      </dl>

      <section aria-labelledby="detail-rides" className="flex flex-col gap-2">
        <h3 id="detail-rides" className="text-h3 text-ink">
          Ostatnie przejazdy
        </h3>
        {user.przejazdy.length === 0 ? (
          <p className="text-body-ui text-muted">Brak przejazdów.</p>
        ) : (
          <ul className="divide-line flex flex-col divide-y">
            {user.przejazdy.map((ride) => (
              <li
                key={ride.id}
                className="text-body-ui flex items-center justify-between gap-3 py-2.5"
              >
                <div className="min-w-0">
                  <p className="text-ink font-semibold">{ride.hulajnoga.kodQr}</p>
                  <p className="text-label text-muted">
                    {formatDateTime(ride.rozpoczecie)} · {RIDE_STATUS_LABEL[ride.status]}
                  </p>
                </div>
                <span className="text-ink shrink-0 font-semibold">{formatPLN(ride.koszt)}</span>
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  )
}

function Field({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="flex min-w-0 flex-col gap-1">
      <dt className="text-label text-muted">{label}</dt>
      <dd className="text-body-ui text-ink m-0 break-words">{children}</dd>
    </div>
  )
}
