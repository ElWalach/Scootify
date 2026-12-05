import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { EmptyState, ErrorState } from './States'

describe('EmptyState', () => {
  it('shows title, description and action', () => {
    render(
      <EmptyState
        title="Brak przejazdów"
        description="Wypożycz pierwszą hulajnogę."
        action={<button>Mapa</button>}
      />,
    )
    expect(screen.getByRole('heading', { name: 'Brak przejazdów' })).toBeInTheDocument()
    expect(screen.getByText('Wypożycz pierwszą hulajnogę.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Mapa' })).toBeInTheDocument()
  })
})

describe('ErrorState', () => {
  it('announces the error and retries', async () => {
    const onRetry = vi.fn()
    render(<ErrorState onRetry={onRetry} />)
    expect(screen.getByRole('alert')).toHaveTextContent('Coś poszło nie tak')
    await userEvent.click(screen.getByRole('button', { name: 'Spróbuj ponownie' }))
    expect(onRetry).toHaveBeenCalledOnce()
  })

  it('hides the retry button without a handler', () => {
    render(<ErrorState message="Błąd" />)
    expect(screen.queryByRole('button')).toBeNull()
  })
})

describe('state heading level', () => {
  it('renders the title as h3 by default and as h2 when the state sits under the page h1', () => {
    const { unmount } = render(<EmptyState title="Brak zadań" />)
    expect(screen.getByRole('heading', { level: 3, name: 'Brak zadań' })).toBeInTheDocument()
    unmount()

    render(<EmptyState title="Brak zadań" headingLevel="h2" />)
    expect(screen.getByRole('heading', { level: 2, name: 'Brak zadań' })).toBeInTheDocument()
  })

  it('keeps the error title level configurable too', () => {
    render(<ErrorState title="Nie udało się" headingLevel="h2" />)
    expect(screen.getByRole('heading', { level: 2, name: 'Nie udało się' })).toBeInTheDocument()
  })
})
