import clsx from 'clsx'
import type { ReactNode } from 'react'
import { BottomSheet } from '../../components/ui'

/**
 * `sheet`: bottom sheet over the map (phone, tablet). `panel`: region in the fixed side panel beside the map (≥ lg).
 * The details sheet can also be a `modal` on tablets; it is decided in `ScooterDetailsSheet`.
 */
export type Presentation = 'sheet' | 'panel'

type ClientPanelProps = {
  label: string
  presentation: Presentation
  className?: string
  children: ReactNode
}

/** Container of the map content: `BottomSheet` on phones/tablets, a plain labelled region in the desktop panel. */
export function ClientPanel({ label, presentation, className, children }: ClientPanelProps) {
  if (presentation === 'sheet') {
    return (
      <BottomSheet label={label} className={className}>
        {children}
      </BottomSheet>
    )
  }
  return (
    <section aria-label={label} className={clsx('flex flex-col px-5 pt-5 pb-5', className)}>
      {children}
    </section>
  )
}
