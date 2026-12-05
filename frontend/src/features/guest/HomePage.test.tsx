import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { describe, expect, it, vi } from 'vitest'
import { catalogHandlers, statsFixture } from '../../test/fixtures/catalog'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import { FAQ_TOPICS, HOME_FAQ } from './faq'
import { HomePage } from './HomePage'
import { expectNoAxeViolations } from '../../test/a11y'

vi.mock('react-leaflet', () => import('../../test/mockReactLeaflet'))

const renderHome = () => renderWithProviders(<HomePage />)

describe('HomePage', () => {
  it('renders the hero with stats formatted pl-PL and CTA links', async () => {
    server.use(...catalogHandlers)
    server.use(
      http.get('/api/stats', () =>
        HttpResponse.json({ pojazdy: 1200, dostepne: 1037, ocena: 4.8 }),
      ),
    )
    renderHome()
    expect(
      screen.getByRole('heading', { level: 1, name: 'Zarządzaj flotą. Jedź dalej.' }),
    ).toBeInTheDocument()
    expect(await screen.findByText('1 037 nowych hulajnóg w Twoim mieście')).toBeInTheDocument()
    expect(screen.getByText('1 200+')).toBeInTheDocument()
    expect(screen.getByText('4,8')).toBeInTheDocument()
    expect(screen.getByText('24/7')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Znajdź hulajnogę' })).toHaveAttribute('href', '/mapa')
    expect(screen.getByRole('link', { name: 'Zobacz cennik' })).toHaveAttribute('href', '#cennik')
    expect(screen.getByRole('link', { name: 'Otwórz pełną mapę' })).toHaveAttribute('href', '/mapa')

    await expectNoAxeViolations()
  })

  it('shows stat skeletons while loading, then the numbers', async () => {
    server.use(...catalogHandlers)
    renderHome()
    expect(screen.getAllByTestId('stat-skeleton').length).toBeGreaterThan(0)
    expect(await screen.findByText(`${statsFixture.pojazdy}+`)).toBeInTheDocument()
    expect(screen.queryByTestId('stat-skeleton')).toBeNull()
  })

  it('falls back to dashes when stats fail', async () => {
    server.use(...catalogHandlers)
    server.use(http.get('/api/stats', () => new HttpResponse(null, { status: 500 })))
    renderHome()
    await waitFor(() => expect(screen.getAllByText('–').length).toBe(2))
    expect(screen.queryByText(/nowych hulajnóg/)).toBeNull()
  })

  it('renders three "how it works" steps', () => {
    server.use(...catalogHandlers)
    renderHome()
    const section = screen.getByRole('region', { name: 'Jak to działa?' })
    expect(within(section).getAllByRole('listitem')).toHaveLength(3)
    expect(within(section).getByText('KROK 1', { exact: false })).toBeInTheDocument()
    expect(
      within(section).getByRole('heading', { name: 'Zeskanuj i odblokuj' }),
    ).toBeInTheDocument()
  })

  it('renders a non-interactive map preview with guest-safe pin labels', async () => {
    server.use(...catalogHandlers)
    renderHome()
    const pins = await screen.findAllByTitle('Hulajnoga dostępna')
    expect(pins.length).toBeGreaterThan(0)
    expect(screen.queryByTitle(/SC-0427/)).toBeNull()
    for (const previews of screen.getAllByRole('img', { name: /Podgląd mapy/ })) {
      expect(previews).toHaveAttribute('inert')
    }
  })

  it('requests only available scooters for the preview', async () => {
    const urls: string[] = []
    server.use(...catalogHandlers)
    server.use(
      http.get('/api/scooters', ({ request }) => {
        urls.push(request.url)
        return HttpResponse.json({ elementy: [], strona: 1, liczba: 50, razem: 0 })
      }),
    )
    renderHome()
    await waitFor(() => expect(urls.length).toBeGreaterThan(0))
    expect(new URL(urls[0]).searchParams.get('status')).toBe('dostepna')
    expect(new URL(urls[0]).searchParams.get('liczba')).toBe('50')
  })

  it('shows four FAQ questions that toggle', async () => {
    server.use(...catalogHandlers)
    renderHome()
    const faq = screen.getByRole('region', { name: 'Najczęstsze pytania' })
    const buttons = within(faq).getAllByRole('button')
    expect(buttons).toHaveLength(4)
    const first = within(faq).getByRole('button', { name: HOME_FAQ[0].pytanie })
    expect(first).toHaveAttribute('aria-expanded', 'false')
    await userEvent.click(first)
    expect(first).toHaveAttribute('aria-expanded', 'true')
    expect(within(faq).getByText(HOME_FAQ[0].odpowiedz)).toBeVisible()
    await userEvent.click(first)
    expect(first).toHaveAttribute('aria-expanded', 'false')
  })
})

describe('faq data', () => {
  it('has the five topics with at least three Q/A each and unique ids', () => {
    expect(FAQ_TOPICS.map((t) => t.id)).toEqual([
      'wypozyczanie',
      'oplaty',
      'parkowanie',
      'usterki',
      'konto',
    ])
    for (const topic of FAQ_TOPICS) expect(topic.pytania.length).toBeGreaterThanOrEqual(3)
    const ids = FAQ_TOPICS.flatMap((t) => t.pytania.map((q) => q.id))
    expect(new Set(ids).size).toBe(ids.length)
  })

  it('selects four home questions', () => {
    expect(HOME_FAQ).toHaveLength(4)
  })
})
