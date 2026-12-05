import { Badge } from '../../../components/ui'
import type { BadgeTone } from '../../../components/ui'
import type { Rola } from '../../../api/types'
import { ROLE_LABEL } from './utils'

const ROLE_TONE: Record<Rola, BadgeTone> = {
  klient: 'neutral',
  serwisant: 'warning',
  administrator: 'danger',
}

export function RoleBadge({ rola }: { rola: Rola }) {
  return <Badge tone={ROLE_TONE[rola]}>{ROLE_LABEL[rola]}</Badge>
}

export function AccountStatusBadge({ zablokowany }: { zablokowany: boolean }) {
  return zablokowany ? (
    <Badge tone="danger">Zablokowany</Badge>
  ) : (
    <Badge tone="success">Aktywny</Badge>
  )
}
