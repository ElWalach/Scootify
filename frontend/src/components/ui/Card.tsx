import clsx from 'clsx'
import type { ComponentPropsWithoutRef, ReactNode } from 'react'
import { Badge } from './Badge'
import type { BadgeTone } from './Badge'

export function Card({ className, ...rest }: ComponentPropsWithoutRef<'div'>) {
  return (
    <div {...rest} className={clsx('rounded-card border-line border bg-white p-6', className)} />
  )
}

type StatTileProps = {
  label: string
  value: ReactNode
  delta?: { text: string; tone?: BadgeTone }
  icon?: ReactNode
  className?: string
}

/** KPI tile: label, big number, optional delta badge and icon. */
export function StatTile({ label, value, delta, icon, className }: StatTileProps) {
  return (
    <Card className={clsx('flex flex-col gap-2', className)}>
      <div className="text-label text-muted flex items-center justify-between gap-2">
        <span>{label}</span>
        {icon && (
          <span aria-hidden className="text-brand">
            {icon}
          </span>
        )}
      </div>
      <div className="text-h2 text-ink font-sans">{value}</div>
      {delta && (
        <div>
          <Badge tone={delta.tone ?? 'success'} dot={false}>
            {delta.text}
          </Badge>
        </div>
      )}
    </Card>
  )
}
