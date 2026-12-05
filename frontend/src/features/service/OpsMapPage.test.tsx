import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { stubViewport } from '../../test/viewport'
import { apiError } from '../../test/fixtures/auth'
import { pageOf } from '../../test/fixtures/catalog'
import {
  serviceMapFixture,
  serviceTaskFixture,
  serviceTaskHandlers,
  serviceTasksFixture,
} from '../../test/fixtures/service/tasks'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import OpsMapPage from './OpsMapPage'
import { expectNoAxeViolations } from '../../test/a11y'

vi.mock('react-leaflet', () => import('../../test/mockReactLeaflet'))

beforeEach(() => server.use(...serviceTaskHandlers))

/** Marker of a scooter on the (mocked) map, named "Hulajnoga SC-0311, bateria 62%" etc. */
const markers = () => screen.queryAllByRole('button', { name: /^Hulajnoga SC-/ })
const chip = (name: string) => screen.findByRole('button', { name })

/** The "Najbliższe zadanie" card once its task has loaded (the sheet is a labelled region). */
const nearestCard = async () => {
  const region = await screen.findByRole('region', { name: 'Najbliższe zadanie' })
  await waitFor(() => expect(within(region).queryByRole('status')).not.toBeInTheDocument())
  return within(region)
}

describe('OpsMapPage – map and counters', () => {
  it('shows the shift, the van and the counters of open tasks', async () => {
    renderWithProviders(<OpsMapPage />, { route: '/serwis' })

    expect(await screen.findByText('Zmiana 14:00–22:00')).toBeInTheDocument()
    expect(screen.getByText('KR 4421')).toBeInTheDocument()
    expect(await chip('Bateria < 20% (14)')).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByRole('button', { name: 'Usterki (6)' })).toHaveAttribute(
      'aria-pressed',
      'false',
    )
    expect(screen.getByRole('button', { name: 'Usterki (6)' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Poza strefą (3)' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Relokacja (2)' })).toBeInTheDocument()

    await expectNoAxeViolations()
  })

  it('starts with the first chip active, so only low-battery pins show; deselecting it shows every scooter', async () => {
    const user = userEvent.setup()
    renderWithProviders(<OpsMapPage />, { route: '/serwis' })

    expect(
      await screen.findByRole('button', { name: 'Hulajnoga SC-0203, bateria 4%' }),
    ).toBeInTheDocument()
    expect(markers().map((m) => m.getAttribute('title'))).toEqual([
      'Hulajnoga SC-0203, bateria 4%',
      'Hulajnoga SC-0872, bateria 18%',
    ])

    await user.click(screen.getByRole('button', { name: 'Bateria < 20% (14)' }))
    expect(markers()).toHaveLength(serviceMapFixture.hulajnogi.length)
  })

  it('filters the pins by the chips: several chips widen the choice, pressing again removes one', async () => {
    const user = userEvent.setup()
    renderWithProviders(<OpsMapPage />, { route: '/serwis' })
    await screen.findByRole('button', { name: 'Hulajnoga SC-0203, bateria 4%' })

    // Battery (default) + usterki: the union of both chips.
    await user.click(await chip('Usterki (6)'))
    expect(screen.getByRole('button', { name: 'Usterki (6)' })).toHaveAttribute(
      'aria-pressed',
      'true',
    )
    expect(markers().map((m) => m.getAttribute('title'))).toEqual([
      'Hulajnoga SC-0311, bateria 62%',
      'Hulajnoga SC-0203, bateria 4%',
      'Hulajnoga SC-0872, bateria 18%',
    ])

    // Pressing the battery chip again leaves usterki only.
    await user.click(screen.getByRole('button', { name: 'Bateria < 20% (14)' }))
    expect(markers().map((m) => m.getAttribute('title'))).toEqual([
      'Hulajnoga SC-0311, bateria 62%',
    ])
  })

  it('explains an empty filter result', async () => {
    const user = userEvent.setup()
    server.use(http.get('/api/service/map', () => HttpResponse.json({ hulajnogi: [], strefy: [] })))
    renderWithProviders(<OpsMapPage />, { route: '/serwis' })

    await user.click(await chip('Relokacja (2)'))

    expect(await screen.findByText('Brak hulajnóg dla wybranego filtra.')).toBeInTheDocument()
  })

  it('shows an error with a retry when the map cannot be loaded', async () => {
    server.use(
      http.get('/api/service/map', () =>
        HttpResponse.json(
          { blad: { kod: 'BLAD_SERWERA', komunikat: 'x', pola: {} } },
          { status: 500 },
        ),
      ),
    )
    renderWithProviders(<OpsMapPage />, { route: '/serwis' })

    expect(await screen.findByText('Nie udało się wczytać mapy')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Spróbuj ponownie' })).toBeInTheDocument()
  })
})

describe('OpsMapPage – nearest task', () => {
  it('shows the nearest task with its priority, distance and navigation link', async () => {
    renderWithProviders(<OpsMapPage />, { route: '/serwis' })
    const card = await nearestCard()

    expect(card.getByText('Uszkodzony hamulec')).toBeInTheDocument()
    expect(card.getByText('SC-0311 · 350 m')).toBeInTheDocument()
    expect(card.getByText('Pilne')).toBeInTheDocument()
    expect(card.getByRole('link', { name: 'Nawiguj' })).toHaveAttribute(
      'href',
      'https://www.google.com/maps/dir/?api=1&destination=50.0701,19.9302',
    )
    expect(card.getByRole('link', { name: 'Nawiguj' })).toHaveAttribute('target', '_blank')
  })

  it('asks for the open tasks ordered from the city centre, only the first one', async () => {
    let requested: URL | undefined
    server.use(
      http.get('/api/service/tasks', ({ request }) => {
        requested = new URL(request.url)
        return HttpResponse.json(pageOf([serviceTasksFixture[0]]))
      }),
    )
    renderWithProviders(<OpsMapPage />, { route: '/serwis' })
    await nearestCard()

    expect(requested?.searchParams.get('lat')).toBe('50.0614')
    expect(requested?.searchParams.get('lng')).toBe('19.9372')
    expect(requested?.searchParams.get('liczba')).toBe('1')
    expect(requested?.searchParams.get('status')).toBeNull()
  })

  it('says so when no task is open', async () => {
    server.use(http.get('/api/service/tasks', () => HttpResponse.json(pageOf([]))))
    renderWithProviders(<OpsMapPage />, { route: '/serwis' })

    expect(await screen.findByText('Brak otwartych zadań')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Rozpocznij' })).not.toBeInTheDocument()
  })

  it('shows an error when the tasks cannot be loaded', async () => {
    server.use(
      http.get('/api/service/tasks', () =>
        HttpResponse.json(
          { blad: { kod: 'BLAD_SERWERA', komunikat: 'x', pola: {} } },
          { status: 500 },
        ),
      ),
    )
    renderWithProviders(<OpsMapPage />, { route: '/serwis' })

    expect(await screen.findByText('Nie udało się pobrać zadań')).toBeInTheDocument()
  })
})

describe('OpsMapPage – start', () => {
  it('starts a repair and opens the report it belongs to', async () => {
    const user = userEvent.setup()
    const { router } = renderWithProviders(<OpsMapPage />, { route: '/serwis' })
    const card = await nearestCard()

    await user.click(card.getByRole('button', { name: 'Rozpocznij' }))

    await waitFor(() => expect(router.state.location.pathname).toBe('/serwis/naprawy/7'))
  })

  it('starts a battery task and opens the scanner for it', async () => {
    const user = userEvent.setup()
    server.use(
      http.get('/api/service/tasks', () => HttpResponse.json(pageOf([serviceTaskFixture()]))),
    )
    const { router } = renderWithProviders(<OpsMapPage />, { route: '/serwis' })
    const card = await nearestCard()
    expect(card.getByText('Bateria 4% — wymiana')).toBeInTheDocument()

    await user.click(card.getByRole('button', { name: 'Rozpocznij' }))

    await waitFor(() => expect(router.state.location.pathname).toBe('/serwis/skanuj'))
    expect(router.state.location.search).toBe('?zadanie=12')
  })

  it('stays on the page and shows the refusal when another serwisant has the task', async () => {
    const user = userEvent.setup()
    server.use(
      http.post('/api/service/tasks/:id/start', () =>
        apiError(409, 'KONFLIKT', 'Zadanie jest przypisane do innego serwisanta.'),
      ),
    )
    const { router } = renderWithProviders(<OpsMapPage />, { route: '/serwis' })
    const card = await nearestCard()

    await user.click(card.getByRole('button', { name: 'Rozpocznij' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Zadanie jest przypisane do innego serwisanta.',
    )
    expect(router.state.location.pathname).toBe('/serwis')
  })
})

describe('OpsMapPage – desktop (lg)', () => {
  beforeEach(() => stubViewport(true))
  afterEach(() => vi.unstubAllGlobals())

  it('fills the main area with the map and puts the next task and the prioritised list in a right panel', async () => {
    renderWithProviders(<OpsMapPage />, { route: '/serwis' })

    const panel = await screen.findByRole('list', { name: 'Zadania wg priorytetu' })
    const open = serviceTasksFixture.filter((task) => task.status === 'otwarte')
    expect(within(panel).getAllByRole('listitem')).toHaveLength(open.length)
    expect(screen.getByRole('region', { name: 'Najbliższe zadanie' })).toBeInTheDocument()
    expect(screen.getByRole('region', { name: 'Mapa hulajnóg' })).toBeInTheDocument()
    expect(screen.getByRole('group', { name: 'Filtr mapy' })).toBeInTheDocument()
  })

  it('does not repeat the shift bar on the map (the sidebar shows it on desktop)', async () => {
    renderWithProviders(<OpsMapPage />, { route: '/serwis' })

    await screen.findByRole('list', { name: 'Zadania wg priorytetu' })
    expect(screen.queryByText('Zmiana 14:00–22:00')).toBeNull()
  })

  it('has no axe violations', async () => {
    renderWithProviders(<OpsMapPage />, { route: '/serwis' })

    await screen.findByRole('list', { name: 'Zadania wg priorytetu' })
    await expectNoAxeViolations()
  })
})
