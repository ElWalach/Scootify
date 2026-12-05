import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { stubViewport } from '../../test/viewport'
import { apiError } from '../../test/fixtures/auth'
import { pageOf } from '../../test/fixtures/catalog'
import {
  serviceSummaryFixture,
  serviceTaskHandlers,
  serviceTasksFixture,
} from '../../test/fixtures/service/tasks'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import TasksPage from './TasksPage'
import { expectNoAxeViolations } from '../../test/a11y'

beforeEach(() => server.use(...serviceTaskHandlers))

/** Titles of the rows of the task list, in on-screen order. */
const rowTitles = async () => {
  const list = await screen.findByRole('list', { name: 'Lista zadań' })
  return within(list)
    .getAllByRole('listitem')
    .map((row) => within(row).getByRole('heading', { level: 3 }).textContent)
}

describe('TasksPage – progress', () => {
  it('shows the day’s progress as "7 / 18" and a bar of the same value', async () => {
    renderWithProviders(<TasksPage />, { route: '/serwis/zadania' })

    expect(await screen.findByText('7 / 18')).toBeInTheDocument()
    const bar = screen.getByRole('progressbar')
    expect(bar).toHaveAttribute('aria-valuenow', '7')
    expect(bar).toHaveAttribute('aria-valuemax', '18')
    expect(bar).toHaveAttribute('aria-valuetext', '7 z 18 wykonanych')

    await expectNoAxeViolations()
  })

  it('shows zero progress for an empty day without dividing by zero', async () => {
    server.use(
      http.get('/api/service/summary', () =>
        HttpResponse.json(serviceSummaryFixture({ wykonaneDzis: 0, wszystkieDzis: 0 })),
      ),
    )
    renderWithProviders(<TasksPage />, { route: '/serwis/zadania' })

    expect(await screen.findByText('0 / 0')).toBeInTheDocument()
    expect(screen.getByRole('progressbar')).toHaveAttribute('aria-valuenow', '0')
  })
})

describe('TasksPage – list', () => {
  it('lists the open tasks in the order of the API: priority, then distance', async () => {
    renderWithProviders(<TasksPage />, { route: '/serwis/zadania' })

    expect(await rowTitles()).toEqual([
      'Uszkodzony hamulec',
      'Bateria 4% — wymiana',
      'Pojazd poza strefą',
      'Relokacja 3 pojazdy',
      'Bateria 18% — wymiana',
    ])
  })

  it('shows the priority, the distance and the scooter code of each row', async () => {
    renderWithProviders(<TasksPage />, { route: '/serwis/zadania' })
    const list = await screen.findByRole('list', { name: 'Lista zadań' })
    const first = within(list).getAllByRole('listitem')[0]

    expect(within(first).getByText('Pilne')).toBeInTheDocument()
    expect(within(first).getByText('350 m')).toBeInTheDocument()
    expect(within(first).getByText('SC-0311')).toBeInTheDocument()
  })

  it('asks for the list from the city centre, with the distance to each task', async () => {
    let requested: URL | undefined
    server.use(
      http.get('/api/service/tasks', ({ request }) => {
        requested = new URL(request.url)
        return HttpResponse.json(pageOf(serviceTasksFixture.slice(0, 1)))
      }),
    )
    renderWithProviders(<TasksPage />, { route: '/serwis/zadania' })
    await screen.findByRole('list', { name: 'Lista zadań' })

    expect(requested?.searchParams.get('lat')).toBe('50.0614')
    expect(requested?.searchParams.get('lng')).toBe('19.9372')
  })

  it('switches between the status tabs', async () => {
    const user = userEvent.setup()
    renderWithProviders(<TasksPage />, { route: '/serwis/zadania' })
    await rowTitles()

    await user.click(screen.getByRole('tab', { name: 'W toku' }))
    expect(await rowTitles()).toEqual(['Bateria 9% — wymiana'])
    expect(screen.getByText('W toku', { selector: 'span' })).toBeInTheDocument()

    await user.click(screen.getByRole('tab', { name: 'Wykonane' }))
    expect(await rowTitles()).toEqual(['Przegląd hulajnogi'])
    expect(screen.getByText('Wykonane', { selector: 'span' })).toBeInTheDocument()
    // finished tasks cannot be started again
    expect(screen.queryByRole('button', { name: /^Rozpocznij/ })).not.toBeInTheDocument()
  })

  it('filters by type with the chips', async () => {
    const user = userEvent.setup()
    renderWithProviders(<TasksPage />, { route: '/serwis/zadania' })
    await rowTitles()

    await user.click(screen.getByRole('button', { name: 'Relokacja' }))
    expect(screen.getByRole('button', { name: 'Relokacja' })).toHaveAttribute(
      'aria-pressed',
      'true',
    )
    expect(await rowTitles()).toEqual(['Relokacja 3 pojazdy'])

    await user.click(screen.getByRole('button', { name: 'Naprawy' }))
    expect(await rowTitles()).toEqual(['Uszkodzony hamulec'])

    await user.click(screen.getByRole('button', { name: 'Wszystkie' }))
    expect(await rowTitles()).toHaveLength(5)
  })

  it('says so when the view has no tasks', async () => {
    const user = userEvent.setup()
    renderWithProviders(<TasksPage />, { route: '/serwis/zadania' })
    await rowTitles()

    await user.click(screen.getByRole('tab', { name: 'W toku' }))
    await user.click(screen.getByRole('button', { name: 'Naprawy' }))

    expect(await screen.findByText('Brak zadań')).toBeInTheDocument()
  })

  it('shows an error with a retry when the list cannot be loaded', async () => {
    server.use(
      http.get('/api/service/tasks', () =>
        HttpResponse.json(
          { blad: { kod: 'BLAD_SERWERA', komunikat: 'x', pola: {} } },
          { status: 500 },
        ),
      ),
    )
    renderWithProviders(<TasksPage />, { route: '/serwis/zadania' })

    expect(await screen.findByText('Nie udało się pobrać zadań')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Spróbuj ponownie' })).toBeInTheDocument()
  })
})

describe('TasksPage – start', () => {
  it('starts a repair from the list and opens its report', async () => {
    const user = userEvent.setup()
    const { router } = renderWithProviders(<TasksPage />, { route: '/serwis/zadania' })
    await rowTitles()

    await user.click(screen.getByRole('button', { name: 'Rozpocznij: Uszkodzony hamulec' }))

    await waitFor(() => expect(router.state.location.pathname).toBe('/serwis/naprawy/7'))
  })

  it('starts a relocation and opens its screen', async () => {
    const user = userEvent.setup()
    const { router } = renderWithProviders(<TasksPage />, { route: '/serwis/zadania' })
    await rowTitles()

    await user.click(screen.getByRole('button', { name: 'Rozpocznij: Relokacja 3 pojazdy' }))

    await waitFor(() => expect(router.state.location.pathname).toBe('/serwis/relokacja/14'))
  })

  it('starts a task without a screen of its own and stays on the list', async () => {
    const user = userEvent.setup()
    const { router } = renderWithProviders(<TasksPage />, { route: '/serwis/zadania' })
    await rowTitles()

    await user.click(screen.getByRole('button', { name: 'Rozpocznij: Pojazd poza strefą' }))

    expect(await screen.findByText('Zadanie rozpoczęte.')).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/serwis/zadania')
  })

  it('shows the refusal of the server when the task belongs to someone else', async () => {
    const user = userEvent.setup()
    server.use(
      http.post('/api/service/tasks/:id/start', () =>
        apiError(409, 'KONFLIKT', 'Zadanie jest przypisane do innego serwisanta.'),
      ),
    )
    const { router } = renderWithProviders(<TasksPage />, { route: '/serwis/zadania' })
    await rowTitles()

    await user.click(screen.getByRole('button', { name: 'Rozpocznij: Uszkodzony hamulec' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Zadanie jest przypisane do innego serwisanta.',
    )
    expect(router.state.location.pathname).toBe('/serwis/zadania')
  })
})

describe('TasksPage – desktop table (lg)', () => {
  beforeEach(() => stubViewport(true))
  afterEach(() => vi.unstubAllGlobals())

  it('lists the open tasks as table rows with the columns of the desktop design', async () => {
    renderWithProviders(<TasksPage />, { route: '/serwis/zadania' })

    const table = await screen.findByRole('table', { name: 'Lista zadań' })
    for (const column of ['Typ', 'Pojazd', 'Priorytet', 'Odległość', 'Status', 'Akcja']) {
      expect(within(table).getByRole('columnheader', { name: column })).toBeInTheDocument()
    }
    const open = serviceTasksFixture.filter((task) => task.status === 'otwarte')
    const body = within(table).getAllByRole('row').slice(1)
    expect(body).toHaveLength(open.length)
    expect(within(body[0]).getByText('Uszkodzony hamulec')).toBeInTheDocument()
  })

  it('keeps the card list off the desktop screen', async () => {
    renderWithProviders(<TasksPage />, { route: '/serwis/zadania' })

    await screen.findByRole('table', { name: 'Lista zadań' })
    expect(screen.queryByRole('list', { name: 'Lista zadań' })).toBeNull()
  })

  it('has no axe violations', async () => {
    renderWithProviders(<TasksPage />, { route: '/serwis/zadania' })

    await screen.findByRole('table', { name: 'Lista zadań' })
    await expectNoAxeViolations()
  })
})
