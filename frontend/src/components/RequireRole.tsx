import type { ReactNode } from 'react'
import type { Rola } from '../api/types'

type RequireRoleProps = { roles: Rola[]; children: ReactNode }

/** Route guard stub – renders its children. Real role checks and redirects arrive with the auth ticket (#19). */
// eslint-disable-next-line @typescript-eslint/no-unused-vars
export function RequireRole({ roles: _roles, children }: RequireRoleProps) {
  return <>{children}</>
}
