import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { catalogHandlers } from '../../test/fixtures/catalog'
import { renderApp, renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import { FAQ_TOPICS } from './faq'
import { HelpPage } from './HelpPage'
import { TERMS } from './terms'
import { expectNoAxeViolations } from '../../test/a11y'

vi.mock('react-leaflet', () => import('../../test/mockReactLeaflet'))

const scrollIntoView = vi.fn()
beforeEach(() => {
  scrollIntoView.mockClear()
  Element.prototype.scrollIntoView = scrollIntoView
})
afterEach(() => {
  // jsdom has no scrollIntoView: restore that
  delete (Element.prototype as { scrollIntoView?: unknown }).scrollIntoView
})

const renderHelp = (route = '/pomoc') => renderWithProviders(<HelpPage />, { route })

const scrolledIds = () => (scrollIntoView.mock.contexts as Element[]).map((el) => el.id)

describe('HelpPage', () => {
  it('renders the header, FAQ grouped by topic (≥ 3 questions each), terms and contact data', async () => {
    renderHelp()
    expect(screen.getByRole('heading', { level: 1, name: 'Centrum pomocy' })).toBeInTheDocument()
    const faq = screen.getByRole('region', { name: 'Najczęstsze pytania' })
    for (const topic of FAQ_TOPICS) {
      expect(topic.pytania.length).toBeGreaterThanOrEqual(3)
      expect(within(faq).getByText(topic.tytul)).toBeInTheDocument()
      for (const q of topic.pytania) {
        expect(within(faq).getByRole('button', { name: q.pytanie })).toBeInTheDocument()
      }
    }
    const terms = screen.getByRole('region', { name: 'Regulamin usługi' })
    for (const t of TERMS) {
      expect(within(terms).getByRole('button', { name: t.tytul })).toBeInTheDocument()
    }
    expect(screen.getByRole('link', { name: 'kontakt@scootify.pl' })).toHaveAttribute(
      'href',
      'mailto:kontakt@scootify.pl',
    )
    expect(screen.getByText('+48 123 456 789 (24/7)')).toBeInTheDocument()
    expect(screen.getByText('ul. Elektryczna 12, 30-001 Kraków')).toBeInTheDocument()
    expect(screen.getByRole('form', { name: 'Formularz kontaktowy' })).toBeInTheDocument()

    await expectNoAxeViolations()
  })

  it('opens the first question by default and toggles answers', async () => {
    renderHelp()
    const first = FAQ_TOPICS[0].pytania[0]
    const second = FAQ_TOPICS[0].pytania[1]
    expect(screen.getByRole('button', { name: first.pytanie })).toHaveAttribute(
      'aria-expanded',
      'true',
    )
    await userEvent.click(screen.getByRole('button', { name: second.pytanie }))
    expect(screen.getByText(second.odpowiedz)).toBeVisible()
    expect(screen.getByRole('button', { name: first.pytanie })).toHaveAttribute(
      'aria-expanded',
      'false',
    )
  })

  it('#regulamin scrolls to the terms and opens §1', () => {
    renderHelp('/pomoc#regulamin')
    expect(scrolledIds()).toEqual(['regulamin'])
    expect(screen.getByRole('button', { name: TERMS[0].tytul })).toHaveAttribute(
      'aria-expanded',
      'true',
    )
    expect(screen.getByText(TERMS[0].punkty[0])).toBeVisible()
    // numbered paragraphs
    expect(screen.getAllByRole('listitem').length).toBeGreaterThanOrEqual(TERMS[0].punkty.length)
  })

  it('#kontakt scrolls to the contact section', () => {
    renderHelp('/pomoc#kontakt')
    expect(scrolledIds()).toEqual(['kontakt'])
  })

  it('does not scroll without a known hash', () => {
    renderHelp('/pomoc#polityka-prywatnosci')
    expect(scrollIntoView).not.toHaveBeenCalled()
  })

  it('in-page chips navigate between sections', async () => {
    renderHelp()
    const nav = screen.getByRole('navigation', { name: 'Sekcje pomocy' })
    await userEvent.click(within(nav).getByRole('link', { name: 'Regulamin' }))
    expect(scrolledIds()).toEqual(['regulamin'])
    expect(screen.getByRole('button', { name: TERMS[0].tytul })).toHaveAttribute(
      'aria-expanded',
      'true',
    )
    await userEvent.click(within(nav).getByRole('link', { name: 'Kontakt' }))
    expect(scrolledIds()).toEqual(['regulamin', 'kontakt'])
  })

  it('top-bar FAQ link from another page lands on /pomoc, scrolls to #faq and opens a question', async () => {
    server.use(...catalogHandlers)
    renderApp('/mapa')
    const bar = screen.getByRole('navigation', { name: 'Menu główne' })
    await userEvent.click(within(bar).getByRole('link', { name: 'FAQ' }))
    expect(await screen.findByRole('heading', { level: 1, name: 'Centrum pomocy' })).toBeVisible()
    expect(scrolledIds()).toContain('faq')
    expect(screen.getByRole('button', { name: FAQ_TOPICS[0].pytania[0].pytanie })).toHaveAttribute(
      'aria-expanded',
      'true',
    )
  })

  it('clicking #faq again reopens the FAQ after the user closed it', async () => {
    renderHelp('/pomoc#faq')
    const first = FAQ_TOPICS[0].pytania[0].pytanie
    await userEvent.click(screen.getByRole('button', { name: first }))
    expect(screen.getByRole('button', { name: first })).toHaveAttribute('aria-expanded', 'false')
    await userEvent.click(
      within(screen.getByRole('navigation', { name: 'Sekcje pomocy' })).getByRole('link', {
        name: 'FAQ',
      }),
    )
    expect(screen.getByRole('button', { name: first })).toHaveAttribute('aria-expanded', 'true')
  })
})
