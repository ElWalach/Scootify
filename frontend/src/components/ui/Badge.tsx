import clsx from 'clsx'
import type { ReactNode } from 'react'

export type BadgeTone = 'success' | 'info' | 'danger' | 'warning' | 'neutral' | 'brand'

const TONES: Record<BadgeTone, string> = {
  success: 'bg-success-bg text-success-fg',
  info: 'bg-info-bg text-info-fg',
  danger: 'bg-danger-bg text-danger-fg',
  warning: 'bg-warning-bg text-warning-fg',
  neutral: 'bg-surface text-muted',
  brand: 'border border-brand bg-white text-brand',
}

type BadgeProps = { tone?: BadgeTone; dot?: boolean; className?: string; children: ReactNode }

export function Badge({ tone = 'neutral', dot = true, className, children }: BadgeProps) {
  return (
    <span
      className={clsx(
        'text-label inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 whitespace-nowrap',
        TONES[tone],
        className,
      )}
    >
      {dot && <span aria-hidden className="size-1.5 rounded-full bg-current" />}
      {children}
    </span>
  )
}

export type ScooterStatus =
  'dostepna' | 'zarezerwowana' | 'w_uzyciu' | 'do_naladowania' | 'w_serwisie'
export type Priority = 'niski' | 'sredni' | 'wysoki' | 'pilne'
export type ReportStatus = 'nowe' | 'przypisane' | 'w_naprawie' | 'rozwiazane'

type Mapped = { label: string; tone: BadgeTone }

export const SCOOTER_STATUS: Record<ScooterStatus, Mapped> = {
  dostepna: { label: 'Dostępna', tone: 'success' },
  zarezerwowana: { label: 'Zarezerwowana', tone: 'brand' },
  w_uzyciu: { label: 'W użyciu', tone: 'info' },
  do_naladowania: { label: 'Do naładowania', tone: 'warning' },
  w_serwisie: { label: 'W serwisie', tone: 'danger' },
}

export const PRIORITY: Record<Priority, Mapped> = {
  niski: { label: 'Niski', tone: 'neutral' },
  sredni: { label: 'Średni', tone: 'info' },
  wysoki: { label: 'Wysoki', tone: 'warning' },
  pilne: { label: 'Pilne', tone: 'danger' },
}

export const REPORT_STATUS: Record<ReportStatus, Mapped> = {
  nowe: { label: 'Nowe', tone: 'danger' },
  przypisane: { label: 'Przypisane', tone: 'info' },
  w_naprawie: { label: 'W naprawie', tone: 'warning' },
  rozwiazane: { label: 'Rozwiązane', tone: 'success' },
}

export const StatusBadge = ({ status }: { status: ScooterStatus }) => (
  <Badge tone={SCOOTER_STATUS[status].tone}>{SCOOTER_STATUS[status].label}</Badge>
)
export const PriorityBadge = ({ priority }: { priority: Priority }) => (
  <Badge tone={PRIORITY[priority].tone}>{PRIORITY[priority].label}</Badge>
)
export const ReportStatusBadge = ({ status }: { status: ReportStatus }) => (
  <Badge tone={REPORT_STATUS[status].tone}>{REPORT_STATUS[status].label}</Badge>
)
