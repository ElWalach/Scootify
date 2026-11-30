import clsx from 'clsx'
import type { ReactNode } from 'react'

type BottomSheetProps = { label: string; children: ReactNode; className?: string }

/** Non-modal mobile sheet with a drag-handle look; place inside a `relative` container (map screens). */
export function BottomSheet({ label, children, className }: BottomSheetProps) {
  return (
    <section
      aria-label={label}
      className={clsx(
        'rounded-t-map absolute inset-x-0 bottom-0 bg-white px-5 pt-3 pb-5 shadow-xl',
        className,
      )}
    >
      <div aria-hidden className="bg-line mx-auto mb-4 h-1 w-10 rounded-full" />
      {children}
    </section>
  )
}
