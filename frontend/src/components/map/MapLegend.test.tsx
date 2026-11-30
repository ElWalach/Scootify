import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { MapLegend } from './MapLegend'

describe('MapLegend', () => {
  it('lists pin variants with counts and zones', () => {
    render(<MapLegend counts={{ available: 862, lowBattery: 93 }} zones={['parkowanie']} />)
    expect(screen.getByRole('region', { name: 'Legenda' })).toBeInTheDocument()
    expect(screen.getByText('Dostępna (862)')).toBeInTheDocument()
    expect(screen.getByText('Niska bateria (93)')).toBeInTheDocument()
    expect(screen.getByText('Strefa parkowania')).toBeInTheDocument()
  })

  it('shows the two main pins without counts by default', () => {
    render(<MapLegend />)
    expect(screen.getByText('Dostępna')).toBeInTheDocument()
    expect(screen.getByText('Niska bateria')).toBeInTheDocument()
    expect(screen.queryByText(/Strefa/)).toBeNull()
  })
})
