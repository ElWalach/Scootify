import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Link } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import { Button } from './Button'
import type { ButtonVariant } from './Button'

describe('Button', () => {
  it.each<[ButtonVariant, string]>([
    ['primary', 'bg-brand'],
    ['outline', 'border-brand'],
    ['accent', 'bg-accent'],
    ['ghost', 'hover:bg-surface'],
    ['dark', 'bg-ink'],
  ])('renders the %s variant with %s', (variant, cls) => {
    render(<Button variant={variant}>Przycisk</Button>)
    expect(screen.getByRole('button', { name: 'Przycisk' })).toHaveClass(cls)
  })

  it('uses 44px height for md and a smaller height for sm', () => {
    render(
      <>
        <Button>md</Button>
        <Button size="sm">sm</Button>
      </>,
    )
    expect(screen.getByText('md')).toHaveClass('h-11')
    expect(screen.getByText('sm')).toHaveClass('h-9')
  })

  it('stretches with fullWidth', () => {
    render(<Button fullWidth>Dalej</Button>)
    expect(screen.getByRole('button')).toHaveClass('w-full')
  })

  it('is busy and not clickable while loading', async () => {
    const onClick = vi.fn()
    render(
      <Button loading onClick={onClick}>
        Zapisz
      </Button>,
    )
    const button = screen.getByRole('button', { name: 'Zapisz' })
    expect(button).toHaveAttribute('aria-busy', 'true')
    expect(button).toBeDisabled()
    await userEvent.click(button)
    expect(onClick).not.toHaveBeenCalled()
  })

  it('fires onClick when enabled and defaults to type=button', async () => {
    const onClick = vi.fn()
    render(<Button onClick={onClick}>Kliknij</Button>)
    await userEvent.click(screen.getByRole('button'))
    expect(onClick).toHaveBeenCalledOnce()
    expect(screen.getByRole('button')).toHaveAttribute('type', 'button')
  })

  it('renders a link via as={Link}', () => {
    render(
      <MemoryRouter>
        <Button as={Link} to="/cennik" variant="accent">
          Cennik
        </Button>
      </MemoryRouter>,
    )
    const link = screen.getByRole('link', { name: 'Cennik' })
    expect(link).toHaveAttribute('href', '/cennik')
    expect(link).toHaveClass('bg-accent')
  })
})
