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
