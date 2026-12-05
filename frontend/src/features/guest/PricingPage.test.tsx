import { screen } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'
import { catalogHandlers } from '../../test/fixtures/catalog'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import { PricingPage } from './PricingPage'
import { expectNoAxeViolations } from '../../test/a11y'

describe('PricingPage', () => {
  it('shows the price list as the page h1 plus the unlock and out-of-zone fee explanations', async () => {
    server.use(...catalogHandlers)
    renderWithProviders(<PricingPage />)
    expect(screen.getByRole('heading', { level: 1, name: 'Cennik' })).toBeInTheDocument()
    expect(await screen.findByRole('heading', { name: 'Pakiet 60 min' })).toBeInTheDocument()
    expect(await screen.findByText('Opłata za odblokowanie – 2,99 zł')).toBeInTheDocument()
    expect(screen.getByText('Opłata za parkowanie poza strefą – 20,00 zł')).toBeInTheDocument()
    expect(screen.getByText(/nie ma żadnych ukrytych kosztów/)).toBeInTheDocument()

    await expectNoAxeViolations()
  })

  it('still explains the fees and offers a retry when the price list fails to load', async () => {
    server.use(http.get('/api/pricing', () => HttpResponse.json({}, { status: 500 })))
    renderWithProviders(<PricingPage />)
    expect(await screen.findByText('Nie udało się pobrać cennika')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Spróbuj ponownie' })).toBeInTheDocument()
    expect(screen.getByText('Opłata za odblokowanie')).toBeInTheDocument()
    expect(screen.getByText(/Opłata za parkowanie poza strefą/)).toBeInTheDocument()
  })
})
