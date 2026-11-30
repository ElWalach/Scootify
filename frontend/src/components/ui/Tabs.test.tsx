import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { Tabs } from './Tabs'

const items = [
  { id: 'new', label: 'Nowe', content: 'Lista nowych' },
  { id: 'done', label: 'Rozwiązane', content: 'Lista rozwiązanych' },
  { id: 'all', label: 'Wszystkie', content: 'Wszystko' },
]

describe('Tabs', () => {
  it('shows the first panel and switches on click', async () => {
    const onChange = vi.fn()
    render(<Tabs label="Zgłoszenia" items={items} onChange={onChange} />)
    expect(screen.getByRole('tab', { name: 'Nowe' })).toHaveAttribute('aria-selected', 'true')
    expect(screen.getByRole('tabpanel')).toHaveTextContent('Lista nowych')
    await userEvent.click(screen.getByRole('tab', { name: 'Rozwiązane' }))
    expect(screen.getByRole('tabpanel')).toHaveTextContent('Lista rozwiązanych')
    expect(onChange).toHaveBeenCalledWith('done')
  })

  it('navigates with arrow keys, Home and End', async () => {
    render(<Tabs label="Zgłoszenia" items={items} />)
    screen.getByRole('tab', { name: 'Nowe' }).focus()
    await userEvent.keyboard('{ArrowRight}')
    expect(screen.getByRole('tab', { name: 'Rozwiązane' })).toHaveFocus()
    await userEvent.keyboard('{End}')
    expect(screen.getByRole('tab', { name: 'Wszystkie' })).toHaveFocus()
    await userEvent.keyboard('{ArrowRight}')
    expect(screen.getByRole('tab', { name: 'Nowe' })).toHaveFocus()
    await userEvent.keyboard('{ArrowLeft}')
    expect(screen.getByRole('tab', { name: 'Wszystkie' })).toHaveAttribute('aria-selected', 'true')
  })

  it('is controllable via value', () => {
    render(<Tabs label="Zgłoszenia" items={items} value="all" />)
    expect(screen.getByRole('tab', { name: 'Wszystkie' })).toHaveAttribute('aria-selected', 'true')
  })
})
