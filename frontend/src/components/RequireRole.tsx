import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router-dom'
import { useMe } from '../api/auth'
import type { Rola } from '../api/types'
import { HOME_BY_ROLE } from '../features/auth/roles'
import { ErrorState, Spinner } from './ui'

type RequireRoleProps = { roles: Rola[]; children: ReactNode }

/**
 * Route guard: spinner while `me` loads, anonymous → `/logowanie?next=<path>`,
 * wrong role → the user's own home. Blocked accounts / network errors show an error state.
 */
export function RequireRole({ roles, children }: RequireRoleProps) {
  const { data: me, isPending, isError, error, refetch } = useMe()
  const { pathname, search } = useLocation()

  if (isPending) {
    return (
      <div className="flex min-h-dvh items-center justify-center">
        <Spinner size={32} />
      </div>
    )
  }
  if (isError) {
    return (
      <ErrorState
        title="Nie udało się sprawdzić sesji"
        message={error.message}
        onRetry={() => void refetch()}
      />
    )
  }
  if (!me) {
    return <Navigate to={`/logowanie?next=${encodeURIComponent(pathname + search)}`} replace />
  }
  if (!roles.includes(me.rola)) return <Navigate to={HOME_BY_ROLE[me.rola]} replace />
  return <>{children}</>
}
