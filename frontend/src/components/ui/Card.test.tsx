import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { Card, StatTile } from './Card'

describe('Card', () => {
  it('renders children with card styling', () => {
    render(<Card data-testid="card">Treść</Card>)
    expect(screen.getByTestId('card')).toHaveClass('rounded-card', 'border-line', 'p-6')
  })
})

describe('StatTile', () => {
  it('shows label, value, delta and icon', () => {
    render(
      <StatTile
        label="Wypożyczenia"
        value="1 200"
        delta={{ text: '+12%' }}
        icon={<svg data-testid="icon" />}
      />,
    )
    expect(screen.getByText('Wypożyczenia')).toBeInTheDocument()
    expect(screen.getByText('1 200')).toBeInTheDocument()
    expect(screen.getByText('+12%')).toHaveClass('bg-success-bg')
    expect(screen.getByTestId('icon')).toBeInTheDocument()
  })

  it('omits the delta when not given', () => {
    render(<StatTile label="Flota" value={42} />)
    expect(screen.queryByText(/%/)).toBeNull()
  })
})
