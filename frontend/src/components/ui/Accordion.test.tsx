import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { Accordion } from './Accordion'

const items = [
  { id: 'a', title: 'Jak wypożyczyć?', content: 'Zeskanuj kod QR.' },
  { id: 'b', title: 'Ile kosztuje?', content: 'Zobacz cennik.' },
]

describe('Accordion', () => {
  it('starts collapsed and toggles with Enter and Space', async () => {
    render(<Accordion items={items} />)
    const first = screen.getByRole('button', { name: 'Jak wypożyczyć?' })
    expect(first).toHaveAttribute('aria-expanded', 'false')
    expect(screen.queryByText('Zeskanuj kod QR.')).not.toBeVisible()

    first.focus()
    await userEvent.keyboard('{Enter}')
    expect(first).toHaveAttribute('aria-expanded', 'true')
    expect(screen.getByText('Zeskanuj kod QR.')).toBeVisible()

    await userEvent.keyboard(' ')
    expect(first).toHaveAttribute('aria-expanded', 'false')
  })

  it('keeps one panel open at a time', async () => {
    render(<Accordion items={items} defaultOpenId="a" />)
    await userEvent.click(screen.getByRole('button', { name: 'Ile kosztuje?' }))
    expect(screen.getByRole('button', { name: 'Jak wypożyczyć?' })).toHaveAttribute(
      'aria-expanded',
      'false',
    )
    expect(screen.getByText('Zobacz cennik.')).toBeVisible()
  })
})
