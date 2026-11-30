import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { Chip } from './Chip'

describe('Chip', () => {
  it('reflects pressed state in aria-pressed', () => {
    const { rerender } = render(<Chip>Dostępne</Chip>)
    expect(screen.getByRole('button', { name: 'Dostępne' })).toHaveAttribute(
      'aria-pressed',
      'false',
    )
    rerender(<Chip pressed>Dostępne</Chip>)
    expect(screen.getByRole('button', { name: 'Dostępne' })).toHaveAttribute('aria-pressed', 'true')
  })

  it('calls onClick', async () => {
    const onClick = vi.fn()
    render(<Chip onClick={onClick}>Filtr</Chip>)
    await userEvent.click(screen.getByRole('button'))
    expect(onClick).toHaveBeenCalledOnce()
  })
})
