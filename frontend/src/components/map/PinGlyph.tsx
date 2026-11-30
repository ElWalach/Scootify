import clsx from 'clsx'
import { Battery, Bike, Clock, Navigation, TriangleAlert } from 'lucide-react'
import type { LucideIcon } from 'lucide-react'
import type { PinVariant } from './types'

const ICONS: Record<PinVariant, LucideIcon> = {
  available: Bike,
  lowBattery: Battery,
  fault: TriangleAlert,
  reserved: Clock,
  inUse: Navigation,
}

type PinGlyphProps = {
  variant: PinVariant
  /** Circle diameter in px (kit: 32 on the map, 22 in the legend). */
  size?: number
  /** Accessible name; the glyph is decorative (`aria-hidden`) when omitted. */
  label?: string
  className?: string
}

/** Round pin from the UI kit. Used for Leaflet markers (via `renderToStaticMarkup`) and the legend. */
export function PinGlyph({ variant, size = 32, label, className }: PinGlyphProps) {
  const Icon = ICONS[variant]
  return (
    <span
      className={clsx('scootify-glyph', `scootify-glyph--${variant}`, className)}
      style={{ '--glyph-size': `${size}px` } as React.CSSProperties}
      {...(label ? { role: 'img', 'aria-label': label } : { 'aria-hidden': true })}
    >
      <Icon size={Math.round(size * 0.55)} strokeWidth={2.25} aria-hidden />
    </span>
  )
}
