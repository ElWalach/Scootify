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

  it('renders the logo as outlined paths: "SC", two O rings and "TIFY", with no text', () => {
    const { container } = render(<Logo />)
    expect(container.querySelectorAll('path')).toHaveLength(6)
    expect(container.querySelector('text')).toBeNull()
    expect(screen.getByRole('img').getAttribute('viewBox')).toMatch(/^0 0 \d+(\.\d+)? \d+(\.\d+)?$/)
  })

  it('brand/dark: outer rings follow currentColor, inner rings use the accent', () => {
    const { container } = render(<Logo variant="brand" />)
    expect(container.querySelectorAll('path.stroke-current')).toHaveLength(2)
    expect(container.querySelectorAll('path.stroke-accent')).toHaveLength(2)
    expect(container.querySelectorAll('path.stroke-white')).toHaveLength(0)
  })

  it('inverse: outer rings use the accent, inner rings are white', () => {
    const { container } = render(<Logo variant="inverse" />)
    expect(container.querySelectorAll('path.stroke-accent')).toHaveLength(2)
    expect(container.querySelectorAll('path.stroke-white')).toHaveLength(2)
    expect(container.querySelectorAll('path.stroke-current')).toHaveLength(0)
  })
})
