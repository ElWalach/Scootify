import { Ban, ShieldCheck, Trash2, Unlock } from 'lucide-react'
import type { AdminUser } from '../../../api/admin/users'
import { Button } from '../../../components/ui'
import { AccountStatusBadge, RoleBadge } from './UserBadges'
import { displayName, formatBalance, formatInt, initials } from './utils'
import type { UserAction } from './utils'

const COLUMNS = ['UŻYTKOWNIK', 'ROLA', 'PRZEJAZDY', 'SALDO', 'STATUS', 'AKCJE']
const OWN_ROW_TITLE = 'Nie możesz zmienić własnego konta'

type UsersTableProps = {
  users: AdminUser[]
  /** Id of the logged-in administrator: their own row has disabled actions. */
  currentUserId: number | undefined
  onOpen: (user: AdminUser) => void
  onAction: (action: UserAction) => void
}

/** Admin users table (Figma admin-06). Scrolls horizontally inside its card on narrow screens. */
export function UsersTable({ users, currentUserId, onOpen, onAction }: UsersTableProps) {
  return (
    <div className="rounded-card border-line overflow-x-auto border bg-white">
      <table className="w-full min-w-[960px] border-collapse text-left">
        <caption className="sr-only">Użytkownicy</caption>
        <thead className="bg-surface">
          <tr>
            {COLUMNS.map((column) => (
              <th key={column} scope="col" className="text-label text-muted px-5 py-3 font-medium">
                {column}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {users.map((user) => (
            <UserRow
              key={user.id}
              user={user}
              own={user.id === currentUserId}
              onOpen={onOpen}
              onAction={onAction}
            />
          ))}
        </tbody>
      </table>
    </div>
  )
}

type UserRowProps = Omit<UsersTableProps, 'users' | 'currentUserId'> & {
  user: AdminUser
  own: boolean
}

function UserRow({ user, own, onOpen, onAction }: UserRowProps) {
  const name = displayName(user)
  const isClient = user.rola === 'klient'
  const title = own ? OWN_ROW_TITLE : undefined
  const blockLabel = user.zablokowany ? 'Odblokuj' : 'Zablokuj'

  return (
    <tr className="border-line text-body-ui text-ink border-t">
      <td className="px-5 py-3">
        <div className="flex items-center gap-3">
          <span
            aria-hidden
            className="bg-accent text-brand text-label flex size-8 shrink-0 items-center justify-center rounded-full font-semibold"
          >
            {initials(user.imieNazwisko ?? user.login)}
          </span>
          <div className="min-w-0">
            <button
              type="button"
              onClick={() => onOpen(user)}
              className="text-ui hover:text-brand block max-w-full truncate text-left font-semibold"
            >
              {name}
            </button>
            <p className="text-label text-muted truncate">{user.email ?? user.login}</p>
          </div>
        </div>
      </td>
      <td className="px-5 py-3">
        <RoleBadge rola={user.rola} />
      </td>
      <td className="px-5 py-3">{isClient ? formatInt(user.liczbaPrzejazdow) : '—'}</td>
      <td className="px-5 py-3">{isClient ? formatBalance(user.saldo) : '—'}</td>
      <td className="px-5 py-3">
        <AccountStatusBadge zablokowany={user.zablokowany} />
      </td>
      <td className="px-5 py-3">
        <div className="flex flex-wrap items-center gap-2">
          <Button
            size="sm"
            variant="outline"
            disabled={own}
            title={title}
            aria-label={`Uprawnienia: ${name}`}
            onClick={() => onAction({ kind: 'role', user })}
          >
            <ShieldCheck aria-hidden size={16} />
            Uprawnienia
          </Button>
          <Button
            size="sm"
            variant="outline"
            disabled={own}
            title={title}
            aria-label={`${blockLabel} konto: ${name}`}
            onClick={() => onAction({ kind: 'block', user })}
          >
            {user.zablokowany ? <Unlock aria-hidden size={16} /> : <Ban aria-hidden size={16} />}
            {blockLabel}
          </Button>
          <button
            type="button"
            disabled={own}
            title={title ?? 'Usuń konto'}
            aria-label={`Usuń konto: ${name}`}
            onClick={() => onAction({ kind: 'delete', user })}
            className="rounded-btn border-line text-danger-fg hover:bg-danger-bg disabled:text-muted flex size-9 items-center justify-center border bg-white disabled:cursor-not-allowed disabled:bg-white disabled:hover:bg-white"
          >
            <Trash2 aria-hidden size={16} />
          </button>
        </div>
      </td>
    </tr>
  )
}
