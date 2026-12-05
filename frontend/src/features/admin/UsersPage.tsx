import clsx from 'clsx'
import { Plus, Search, Users } from 'lucide-react'
import { useEffect, useState } from 'react'
import { useAdminUsers } from '../../api/admin/users'
import type { AdminUser, AdminUserQuery } from '../../api/admin/users'
import { useMe } from '../../api/auth'
import type { Rola } from '../../api/types'
import { Button, Chip, EmptyState, ErrorState, Pagination, Spinner } from '../../components/ui'
import { CreateUserDialog } from './users/CreateUserDialog'
import { UserActionDialog } from './users/UserActionDialog'
import { UserDetailDialog } from './users/UserDetailDialog'
import { UsersTable } from './users/UsersTable'
import { pageSummary } from './users/utils'
import type { UserAction } from './users/utils'

/** `/admin/uzytkownicy` – search, role and blocked filters, the users table and its row actions (spec A-3). */

const PAGE_SIZE = 20
const SEARCH_DELAY_MS = 300
const NOTICE_MS = 5000

type RoleFilter = Rola | 'wszyscy'

const ROLE_FILTERS: { value: RoleFilter; label: string }[] = [
  { value: 'wszyscy', label: 'Wszyscy' },
  { value: 'klient', label: 'Klienci' },
  { value: 'serwisant', label: 'Serwisanci' },
  { value: 'administrator', label: 'Administratorzy' },
]

function useDebouncedValue<T>(value: T, delay: number): T {
  const [debounced, setDebounced] = useState(value)
  useEffect(() => {
    const timer = setTimeout(() => setDebounced(value), delay)
    return () => clearTimeout(timer)
  }, [value, delay])
  return debounced
}

export default function UsersPage() {
  const currentUserId = useMe().data?.id
  const [search, setSearch] = useState('')
  const q = useDebouncedValue(search.trim(), SEARCH_DELAY_MS)
  const [role, setRole] = useState<RoleFilter>('wszyscy')
  const [blockedOnly, setBlockedOnly] = useState(false)
  const [strona, setStrona] = useState(1)
  const [action, setAction] = useState<UserAction | null>(null)
  const [creating, setCreating] = useState(false)
  const [detailId, setDetailId] = useState<number | null>(null)
  const [notice, setNotice] = useState<string | null>(null)

  useEffect(() => {
    if (!notice) return
    const timer = setTimeout(() => setNotice(null), NOTICE_MS)
    return () => clearTimeout(timer)
  }, [notice])

  const query: AdminUserQuery = {
    q: q || undefined,
    rola: role === 'wszyscy' ? undefined : role,
    zablokowany: blockedOnly ? true : undefined,
    strona,
    liczba: PAGE_SIZE,
  }
  const users = useAdminUsers(query)
  const page = users.data

  const changeRole = (value: RoleFilter) => {
    setRole(value)
    setStrona(1)
  }

  return (
    <div className="flex flex-col gap-6">
      <header className="flex flex-col gap-4 xl:flex-row xl:items-center xl:justify-between">
        <div>
          <h1 className="text-h2 text-brand">Użytkownicy</h1>
          <p className="text-body-ui text-muted">Zarządzanie kontami, rolami i blokadami</p>
        </div>
        <div className="flex flex-col gap-3 sm:flex-row">
          <div className="relative sm:w-72">
            <Search
              aria-hidden
              size={18}
              className="text-muted pointer-events-none absolute top-1/2 left-3 -translate-y-1/2"
            />
            <input
              type="search"
              aria-label="Szukaj użytkowników"
              placeholder="Szukaj…"
              value={search}
              onChange={(e) => {
                setSearch(e.target.value)
                setStrona(1)
              }}
              className="rounded-btn border-line text-body-ui text-ink placeholder:text-muted focus-visible:border-brand h-11 w-full border bg-white pr-3 pl-10"
            />
          </div>
          <Button onClick={() => setCreating(true)}>
            <Plus aria-hidden size={18} />
            Dodaj użytkownika
          </Button>
        </div>
      </header>

      <div role="group" aria-label="Filtry użytkowników" className="flex flex-wrap gap-2">
        {ROLE_FILTERS.map((filter) => (
          <Chip
            key={filter.value}
            pressed={role === filter.value}
            onClick={() => changeRole(filter.value)}
          >
            {filter.label}
          </Chip>
        ))}
        <Chip
          pressed={blockedOnly}
          onClick={() => {
            setBlockedOnly((value) => !value)
            setStrona(1)
          }}
        >
          Zablokowani
        </Chip>
      </div>

      {notice && (
        <p role="status" className="text-body-ui text-success-fg">
          {notice}
        </p>
      )}

      {users.isPending && (
        <div className="flex justify-center py-16">
          <Spinner size={32} />
        </div>
      )}

      {users.isError && (
        <div className="rounded-card border-line border bg-white">
          <ErrorState
            message="Nie udało się pobrać listy użytkowników."
            onRetry={() => users.refetch()}
          />
        </div>
      )}

      {page && page.razem === 0 && (
        <div className="rounded-card border-line border bg-white">
          <EmptyState
            icon={<Users size={24} />}
            title="Brak użytkowników"
            description="Żaden użytkownik nie pasuje do wybranych filtrów."
          />
        </div>
      )}

      {page && page.razem > 0 && (
        <>
          <div
            aria-busy={users.isPlaceholderData || undefined}
            className={clsx(users.isPlaceholderData && 'opacity-60 transition-opacity')}
          >
            <UsersTable
              users={page.elementy}
              currentUserId={currentUserId}
              onOpen={(user: AdminUser) => setDetailId(user.id)}
              onAction={setAction}
            />
          </div>
          <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
            <p className="text-body-ui text-muted">
              {pageSummary(page.strona, page.liczba, page.razem)}
            </p>
            <Pagination
              page={strona}
              pageCount={Math.ceil(page.razem / PAGE_SIZE)}
              onPageChange={setStrona}
            />
          </div>
        </>
      )}

      {action && (
        <UserActionDialog
          action={action}
          onClose={() => setAction(null)}
          onDone={(message) => {
            setAction(null)
            setNotice(message)
          }}
        />
      )}

      {creating && (
        <CreateUserDialog
          onClose={() => setCreating(false)}
          onCreated={(message) => {
            setCreating(false)
            setNotice(message)
          }}
        />
      )}

      {detailId !== null && <UserDetailDialog id={detailId} onClose={() => setDetailId(null)} />}
    </div>
  )
}
