import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { Badge, PriorityBadge, ReportStatusBadge, StatusBadge } from './Badge'
import type { Priority, ReportStatus, ScooterStatus } from './Badge'

describe('Badge', () => {
  it('applies the tone classes', () => {
    render(<Badge tone="success">Status</Badge>)
    expect(screen.getByText('Status')).toHaveClass('bg-success-bg', 'text-success-fg')
  })

  it('can hide the dot', () => {
    const { container } = render(<Badge dot={false}>Bez kropki</Badge>)
    expect(container.querySelector('span span')).toBeNull()
  })
})

describe('StatusBadge', () => {
  it.each<[ScooterStatus, string, string]>([
    ['dostepna', 'Dostępna', 'bg-success-bg'],
    ['zarezerwowana', 'Zarezerwowana', 'border-brand'],
    ['w_uzyciu', 'W użyciu', 'bg-info-bg'],
    ['do_naladowania', 'Do naładowania', 'bg-warning-bg'],
    ['w_serwisie', 'W serwisie', 'bg-danger-bg'],
  ])('maps %s to "%s"', (status, label, cls) => {
    render(<StatusBadge status={status} />)
    expect(screen.getByText(label)).toHaveClass(cls)
  })
})

describe('PriorityBadge / ReportStatusBadge', () => {
  it.each<[Priority, string]>([
    ['niski', 'Niski'],
    ['sredni', 'Średni'],
    ['wysoki', 'Wysoki'],
    ['pilne', 'Pilne'],
  ])('labels priority %s', (priority, label) => {
    render(<PriorityBadge priority={priority} />)
    expect(screen.getByText(label)).toBeInTheDocument()
  })

  it.each<[ReportStatus, string]>([
    ['nowe', 'Nowe'],
    ['przypisane', 'Przypisane'],
    ['w_naprawie', 'W naprawie'],
    ['rozwiazane', 'Rozwiązane'],
  ])('labels report status %s', (status, label) => {
    render(<ReportStatusBadge status={status} />)
    expect(screen.getByText(label)).toBeInTheDocument()
  })
})
