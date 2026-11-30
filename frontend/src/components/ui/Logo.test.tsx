import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { Logo } from './Logo'

describe('Logo', () => {
  it('has the accessible name "Scootify"', () => {
    render(<Logo />)
    expect(screen.getByRole('img', { name: 'Scootify' })).toBeInTheDocument()
  })

  it.each([
    ['brand', 'text-brand'],
    ['inverse', 'text-white'],
    ['dark', 'text-ink'],
  ] as const)('colors the %s variant with %s', (variant, cls) => {
    render(<Logo variant={variant} />)
    expect(screen.getByRole('img')).toHaveClass(cls)
  })

  it('draws the two O letters as rings', () => {
    const { container } = render(<Logo />)
    expect(container.querySelectorAll('circle.stroke-accent')).toHaveLength(2)
  })
})
