import clsx from 'clsx'
import type { ComponentPropsWithoutRef } from 'react'

type ChipProps = Omit<ComponentPropsWithoutRef<'button'>, 'aria-pressed'> & { pressed?: boolean }

/** Toggle filter chip. */
export function Chip({ pressed = false, className, type = 'button', ...rest }: ChipProps) {
  return (
    <button
      type={type}
      aria-pressed={pressed}
      {...rest}
      className={clsx(
        'text-body-ui inline-flex h-9 items-center gap-1.5 rounded-full border px-4 font-medium transition-colors',
        pressed
          ? 'border-brand bg-brand text-white'
          : 'border-line text-ink hover:bg-surface bg-white',
        className,
      )}
    />
  )
}
