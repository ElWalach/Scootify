import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { BottomSheet } from './BottomSheet'

describe('BottomSheet', () => {
  it('renders a labelled region with its content', () => {
    render(<BottomSheet label="Szczegóły hulajnogi">SC-0427</BottomSheet>)
    expect(screen.getByRole('region', { name: 'Szczegóły hulajnogi' })).toHaveTextContent('SC-0427')
  })
})
