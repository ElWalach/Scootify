import type { ReactNode } from 'react'
import { Button } from './Button'

/** Heading level of the state title. Use `h2` when the state sits directly under the page `h1` (no section). */
type HeadingLevel = 'h2' | 'h3'

type EmptyStateProps = {
  title: string
  description?: string
  icon?: ReactNode
  action?: ReactNode
  headingLevel?: HeadingLevel
}

export function EmptyState({
  title,
  description,
  icon,
  action,
  headingLevel: Heading = 'h3',
}: EmptyStateProps) {
  return (
    <div className="flex flex-col items-center gap-3 px-6 py-12 text-center">
      {icon && (
        <span
          aria-hidden
          className="bg-surface text-brand flex size-14 items-center justify-center rounded-full"
        >
          {icon}
        </span>
      )}
      <Heading className="text-h3 text-ink">{title}</Heading>
      {description && <p className="text-body-ui text-muted max-w-sm">{description}</p>}
      {action}
    </div>
  )
}

type ErrorStateProps = {
  title?: string
  message?: string
  onRetry?: () => void
  headingLevel?: HeadingLevel
}

export function ErrorState({
  title = 'Coś poszło nie tak',
  message = 'Nie udało się pobrać danych. Spróbuj ponownie.',
  onRetry,
  headingLevel: Heading = 'h3',
}: ErrorStateProps) {
  return (
    <div role="alert" className="flex flex-col items-center gap-3 px-6 py-12 text-center">
      <Heading className="text-h3 text-danger-fg">{title}</Heading>
      <p className="text-body-ui text-muted max-w-sm">{message}</p>
      {onRetry && (
        <Button variant="outline" onClick={onRetry}>
          Spróbuj ponownie
        </Button>
      )}
    </div>
  )
}
