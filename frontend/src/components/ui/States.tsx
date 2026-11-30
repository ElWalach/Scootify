import type { ReactNode } from 'react'
import { Button } from './Button'

type EmptyStateProps = { title: string; description?: string; icon?: ReactNode; action?: ReactNode }

export function EmptyState({ title, description, icon, action }: EmptyStateProps) {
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
      <h3 className="text-h3 text-ink">{title}</h3>
      {description && <p className="text-body-ui text-muted max-w-sm">{description}</p>}
      {action}
    </div>
  )
}

type ErrorStateProps = { title?: string; message?: string; onRetry?: () => void }

export function ErrorState({
  title = 'Coś poszło nie tak',
  message = 'Nie udało się pobrać danych. Spróbuj ponownie.',
  onRetry,
}: ErrorStateProps) {
  return (
    <div role="alert" className="flex flex-col items-center gap-3 px-6 py-12 text-center">
      <h3 className="text-h3 text-danger-fg">{title}</h3>
      <p className="text-body-ui text-muted max-w-sm">{message}</p>
      {onRetry && (
        <Button variant="outline" onClick={onRetry}>
          Spróbuj ponownie
        </Button>
      )}
    </div>
  )
}
