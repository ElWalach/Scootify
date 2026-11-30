import clsx from 'clsx'
import { Loader2 } from 'lucide-react'

type SpinnerProps = { size?: number; label?: string; className?: string }

export function Spinner({ size = 24, label = 'Ładowanie…', className }: SpinnerProps) {
  return (
    <span role="status" className={clsx('text-brand inline-flex', className)}>
      <Loader2 aria-hidden size={size} className="animate-spin" />
      <span className="sr-only">{label}</span>
    </span>
  )
}
