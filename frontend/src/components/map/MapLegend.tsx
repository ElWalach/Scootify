import clsx from 'clsx'
import { PinGlyph } from './PinGlyph'
import { PIN_VARIANT_LABEL } from './pins'
import { ZONE_TYPE_LABEL } from './zones'
import type { PinVariant, ZoneType } from './types'

export type LegendCounts = Partial<Record<PinVariant, number>>

type MapLegendProps = {
  /** Pin variants to list, with optional counts → "Dostępna (862)". */
  counts?: LegendCounts
  /** Zone types to list. */
  zones?: ZoneType[]
  className?: string
}

const ZONE_SWATCH: Record<ZoneType, string> = {
  parkowanie: 'border-success-fg bg-success-bg',
  popyt: 'border-accent bg-warning-bg',
  obszar: 'border-brand border-dashed bg-surface',
}

const VARIANT_ORDER: PinVariant[] = ['available', 'lowBattery', 'reserved', 'inUse', 'fault']

export function MapLegend({
  counts = { available: undefined, lowBattery: undefined },
  zones = [],
  className,
}: MapLegendProps) {
  const variants = VARIANT_ORDER.filter((v) => v in counts)
  return (
    <section
      aria-label="Legenda"
      className={clsx('border-line rounded-card border bg-white p-4', className)}
    >
      <h2 className="text-ui text-ink mb-3">Legenda</h2>
      <ul className="flex flex-col gap-3">
        {variants.map((variant) => (
          <li key={variant} className="text-body-ui flex items-center gap-2.5">
            <PinGlyph variant={variant} size={22} />
            <span>
              {PIN_VARIANT_LABEL[variant]}
              {counts[variant] !== undefined && ` (${counts[variant]})`}
            </span>
          </li>
        ))}
        {zones.map((typ) => (
          <li key={typ} className="text-body-ui flex items-center gap-2.5">
            <span
              aria-hidden
              className={clsx('h-4 w-[22px] rounded-sm border-[1.5px]', ZONE_SWATCH[typ])}
            />
            <span>{ZONE_TYPE_LABEL[typ]}</span>
          </li>
        ))}
      </ul>
    </section>
  )
}
