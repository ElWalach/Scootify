import clsx from 'clsx'
import { Loader2 } from 'lucide-react'
import type { ComponentPropsWithoutRef, ElementType } from 'react'

export type ButtonVariant = 'primary' | 'outline' | 'accent' | 'ghost' | 'dark'
export type ButtonSize = 'md' | 'sm'

type ButtonOwnProps = {
  variant?: ButtonVariant
  size?: ButtonSize
  fullWidth?: boolean
  loading?: boolean
}

export type ButtonProps<T extends ElementType = 'button'> = ButtonOwnProps & {
  /** Render another element/component instead of `<button>`, e.g. `as={Link}`. */
  as?: T
} & Omit<ComponentPropsWithoutRef<T>, keyof ButtonOwnProps | 'as'>

const VARIANTS: Record<ButtonVariant, string> = {
  primary: 'bg-brand text-white hover:bg-brand-2 disabled:hover:bg-line',
  outline:
    'border border-brand bg-white text-brand hover:bg-surface disabled:border-line disabled:hover:bg-white',
  accent: 'bg-accent text-brand hover:opacity-90',
  ghost: 'text-ink hover:bg-surface',
  dark: 'bg-ink text-white hover:opacity-90',
}

const SIZES: Record<ButtonSize, string> = {
  md: 'h-11 px-5 text-ui',
  sm: 'h-9 px-3 text-body-ui font-semibold',
}

export function Button<T extends ElementType = 'button'>({
  as,
  variant = 'primary',
  size = 'md',
  fullWidth,
  loading,
  className,
  children,
  ...rest
}: ButtonProps<T>) {
  const Component: ElementType = as ?? 'button'
  const isButton = Component === 'button'
  const disabled = Boolean((rest as { disabled?: boolean }).disabled) || loading
  const props: Record<string, unknown> = { ...rest }
  if (isButton) {
    props.type ??= 'button'
    props.disabled = disabled
  } else if (disabled) {
    props['aria-disabled'] = true
  }
  return (
    <Component
      {...props}
      aria-busy={loading || undefined}
      className={clsx(
        'rounded-btn inline-flex items-center justify-center gap-2 font-sans transition-colors',
        'disabled:bg-line disabled:text-muted disabled:cursor-not-allowed',
        'aria-disabled:bg-line aria-disabled:text-muted aria-disabled:pointer-events-none',
        VARIANTS[variant],
        SIZES[size],
        fullWidth && 'w-full',
        className,
      )}
    >
      {loading && <Loader2 aria-hidden size={18} className="animate-spin" />}
      {children}
    </Component>
  )
}
