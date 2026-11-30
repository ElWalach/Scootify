import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'
import { catalogHandlers, pricingFixture } from '../../test/fixtures/catalog'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import { PricingSection } from './PricingSection'

describe('PricingSection', () => {
  it('renders a card per plan with formatted prices and features', async () => {
    server.use(...catalogHandlers)
    renderWithProviders(<PricingSection />)
    expect(screen.getByTestId('pricing-skeleton')).toBeInTheDocument()
    const minute = (await screen.findByRole('heading', { name: 'Na minutę' })).closest('li')!
    expect(within(minute).getByText('0,59 zł')).toBeInTheDocument()
    expect(within(minute).getByText('/ min')).toBeInTheDocument()
    expect(within(minute).getByText('+ 2,99 zł za odblokowanie')).toBeInTheDocument()
    expect(within(minute).getByText('Bez zobowiązań')).toBeInTheDocument()
    expect(screen.getByText('99 zł')).toBeInTheDocument()
    expect(screen.getAllByRole('link', { name: /Wybierz/ })).toHaveLength(pricingFixture.length)
  })

  it('highlights only the "wyrozniony" plan with a badge and primary button', async () => {
    server.use(...catalogHandlers)
    renderWithProviders(<PricingSection />)
    const featured = (await screen.findByRole('heading', { name: 'Pakiet 60 min' })).closest('li')!
    expect(within(featured).getByText('Najpopularniejszy')).toBeInTheDocument()
    expect(featured).toHaveClass('border-brand')
    expect(within(featured).getByRole('link', { name: /Wybierz/ })).toHaveClass('bg-brand')
    expect(screen.getAllByText('Najpopularniejszy')).toHaveLength(1)
    const other = screen.getByRole('heading', { name: 'Abonament' }).closest('li')!
    expect(within(other).getByRole('link', { name: /Wybierz/ })).toHaveClass('border-brand')
  })

  it('links "Wybierz" to /rejestracja and honours id/heading props', async () => {
    server.use(...catalogHandlers)
    const { container } = renderWithProviders(
      <PricingSection id="plany" heading="Wybierz plan" headingLevel="h1" subheading="" />,
    )
    expect(screen.getByRole('heading', { level: 1, name: 'Wybierz plan' })).toBeInTheDocument()
    expect(container.querySelector('#plany')).not.toBeNull()
    const links = await screen.findAllByRole('link', { name: /Wybierz:/ })
    expect(links[0]).toHaveAttribute('href', '/rejestracja')
  })

  it('shows an error state and retries', async () => {
    let fail = true
    server.use(
      http.get('/api/pricing', () =>
        fail ? new HttpResponse(null, { status: 500 }) : HttpResponse.json(pricingFixture),
      ),
    )
    renderWithProviders(<PricingSection />)
    expect(await screen.findByRole('alert')).toHaveTextContent('Nie udało się pobrać cennika')
    fail = false
    await userEvent.click(screen.getByRole('button', { name: 'Spróbuj ponownie' }))
    expect(await screen.findByRole('heading', { name: 'Na minutę' })).toBeInTheDocument()
    expect(screen.queryByRole('alert')).toBeNull()
  })
})
