import clsx from 'clsx'

export type LogoVariant = 'brand' | 'inverse' | 'dark'

const COLORS: Record<LogoVariant, string> = {
  brand: 'text-brand',
  inverse: 'text-white',
  dark: 'text-ink',
}

type LogoProps = { variant?: LogoVariant; className?: string }

/** "SCOOTIFY" wordmark (Raleway ExtraBold) with the two O's drawn as accent rings. */
export function Logo({ variant = 'brand', className }: LogoProps) {
  const text = 'fill-current font-display text-[28px] font-extrabold'
  return (
    <svg
      role="img"
      aria-label="Scootify"
      viewBox="0 0 164 32"
      className={clsx('h-6 w-auto', COLORS[variant], className)}
    >
      <g aria-hidden>
        <text x="0" y="26" textLength="42" lengthAdjust="spacingAndGlyphs" className={text}>
          SC
        </text>
        {[54, 77].map((cx) => (
          <g key={cx}>
            <circle cx={cx} cy="17" r="9.5" className="stroke-accent fill-none" strokeWidth="4" />
            <circle cx={cx} cy="17" r="6" className="fill-none stroke-current" strokeWidth="1.5" />
          </g>
        ))}
        <text x="92" y="26" textLength="72" lengthAdjust="spacingAndGlyphs" className={text}>
          TIFY
        </text>
      </g>
    </svg>
  )
}
