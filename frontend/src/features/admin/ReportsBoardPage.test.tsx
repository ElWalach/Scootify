import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { beforeEach, describe, expect, it } from 'vitest'
import { adminReportHandlers, adminReportsFixture } from '../../test/fixtures/admin/reports'
import { pageOf } from '../../test/fixtures/catalog'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import ReportsBoardPage from './ReportsBoardPage'
import { expectNoAxeViolations } from '../../test/a11y'

/** Column = the `<section>` labelled by its heading; the name is the label plus the count ("Nowe2"). */
const columnOf = (label: string) =>
  screen.getByRole('region', { name: new RegExp(`^${label}\\d*$`) })
const cardOf = async (code: string) => (await screen.findByText(code)).closest('li') as HTMLElement

beforeEach(() => server.use(...adminReportHandlers()))

describe('ReportsBoardPage – board', () => {
  it('shows four columns with counts and the cards of each status', async () => {
    renderWithProviders(<ReportsBoardPage />)

    const nowe = columnOf('Nowe')
    expect(await within(nowe).findByText('SC-0311')).toBeInTheDocument()
    expect(within(nowe).getByText('SC-0872')).toBeInTheDocument()
    expect(within(nowe).getByText('2')).toBeInTheDocument()

    expect(within(columnOf('Przypisane')).getByText('SC-0125')).toBeInTheDocument()
    expect(within(columnOf('W naprawie')).getByText('SC-0918')).toBeInTheDocument()
    expect(within(columnOf('Rozwiązane')).getByText('SC-0555')).toBeInTheDocument()
    expect(within(columnOf('Rozwiązane')).getByText('Ewa Mazur')).toBeInTheDocument()
    expect(within(await cardOf('SC-0311')).getByText('Pilne')).toBeInTheDocument()
    expect(within(await cardOf('SC-0311')).getByText('Anna Nowak · 12 min')).toBeInTheDocument()

    await expectNoAxeViolations()
  })

  it('assigns a serwisant from the details dialog and moves the card to Przypisane', async () => {
    const user = userEvent.setup()
    renderWithProviders(<ReportsBoardPage />)

    await user.click(
      await within(await cardOf('SC-0311')).findByRole('button', { name: '+ Przypisz serwisanta' }),
    )
    const dialog = await screen.findByRole('dialog', { name: 'Szczegóły zgłoszenia' })
    await within(dialog).findByText('Anna Nowak')
    await user.selectOptions(within(dialog).getByLabelText('Serwisant'), 'Ewa Mazur')
    await user.click(within(dialog).getByRole('button', { name: 'Zapisz zmiany' }))

    expect(await within(columnOf('Przypisane')).findByText('SC-0311')).toBeInTheDocument()
    await waitFor(() =>
      expect(within(columnOf('Nowe')).queryByText('SC-0311')).not.toBeInTheDocument(),
    )
    expect(within(await cardOf('SC-0311')).getByText('Ewa Mazur')).toBeInTheDocument()
  })

  it('moves a card with its quick action button', async () => {
    const user = userEvent.setup()
    renderWithProviders(<ReportsBoardPage />)

    await user.click(
      await within(await cardOf('SC-0125')).findByRole('button', { name: 'W naprawie SC-0125' }),
    )

    expect(await within(columnOf('W naprawie')).findByText('SC-0125')).toBeInTheDocument()
    expect(within(columnOf('Przypisane')).queryByText('SC-0125')).not.toBeInTheDocument()
  })

  it('moves the card optimistically and rolls back with the error when the server refuses', async () => {
    const user = userEvent.setup()
    let release!: () => void
    const gate = new Promise<void>((resolve) => (release = resolve))
    server.use(
      http.patch('/api/admin/reports/5', async () => {
        await gate
        return HttpResponse.json(
          {
            blad: {
              kod: 'KONFLIKT',
              komunikat: 'Nie można zmienić statusu tego zgłoszenia.',
              pola: {},
            },
          },
          { status: 409 },
        )
      }),
    )
    renderWithProviders(<ReportsBoardPage />)

    await user.click(
      await within(await cardOf('SC-0918')).findByRole('button', { name: 'Rozwiąż SC-0918' }),
    )
    expect(await within(columnOf('Rozwiązane')).findByText('SC-0918')).toBeInTheDocument()

    release()
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Nie można zmienić statusu tego zgłoszenia.',
    )
    expect(await within(columnOf('W naprawie')).findByText('SC-0918')).toBeInTheDocument()
    expect(within(columnOf('Rozwiązane')).queryByText('SC-0918')).not.toBeInTheDocument()
  })

  it('filters the loaded cards by priority and by search text', async () => {
    const user = userEvent.setup()
    renderWithProviders(<ReportsBoardPage />)
    await within(columnOf('Nowe')).findByText('SC-0311')

    await user.selectOptions(screen.getByRole('combobox', { name: 'Priorytet' }), 'Pilne')
    expect(screen.queryByText('SC-0872')).not.toBeInTheDocument()
    expect(within(columnOf('Przypisane')).queryByText('SC-0125')).not.toBeInTheDocument()
    expect(within(columnOf('Nowe')).getByText('SC-0311')).toBeInTheDocument()

    await user.selectOptions(screen.getByRole('combobox', { name: 'Priorytet' }), '')
    await user.type(screen.getByRole('searchbox', { name: 'Szukaj zgłoszeń' }), 'sc-0918')
    expect(screen.queryByText('SC-0311')).not.toBeInTheDocument()
    expect(within(columnOf('W naprawie')).getByText('SC-0918')).toBeInTheDocument()
  })

  it('shows an empty state for a column without reports', async () => {
    server.use(
      http.get('/api/reports', ({ request }) => {
        const status = new URL(request.url).searchParams.get('status')
        const list = adminReportsFixture.filter(
          (r) => r.status === status && status !== 'rozwiazane',
        )
        return HttpResponse.json(pageOf(list))
      }),
    )
    renderWithProviders(<ReportsBoardPage />)

    const rozwiazane = columnOf('Rozwiązane')
    expect(await within(rozwiazane).findByText('Brak zgłoszeń')).toBeInTheDocument()
    expect(within(rozwiazane).getByText('0')).toBeInTheDocument()
  })

  it('shows an error state for a failed column and retries it', async () => {
    const user = userEvent.setup()
    let fail = true
    server.use(
      http.get('/api/reports', ({ request }) => {
        const status = new URL(request.url).searchParams.get('status')
        if (status === 'nowe' && fail) {
          return HttpResponse.json(
            { blad: { kod: 'BLAD_SERWERA', komunikat: 'x', pola: {} } },
            { status: 500 },
          )
        }
        return HttpResponse.json(pageOf(adminReportsFixture.filter((r) => r.status === status)))
      }),
    )
    renderWithProviders(<ReportsBoardPage />)

    const nowe = columnOf('Nowe')
    expect(await within(nowe).findByText('Nie udało się pobrać zgłoszeń.')).toBeInTheDocument()
    fail = false
    await user.click(within(nowe).getByRole('button', { name: 'Spróbuj ponownie' }))
    expect(await within(nowe).findByText('SC-0311')).toBeInTheDocument()
  })
})

describe('ReportsBoardPage – details and tasks', () => {
  it('renders the report photo through resolveApiUrl', async () => {
    const user = userEvent.setup()
    renderWithProviders(<ReportsBoardPage />)

    await user.click(
      await within(await cardOf('SC-0125')).findByRole('button', { name: 'Szczegóły SC-0125' }),
    )
    const dialog = await screen.findByRole('dialog', { name: 'Szczegóły zgłoszenia' })
    expect(
      await within(dialog).findByRole('img', { name: 'Zdjęcie usterki SC-0125' }),
    ).toHaveAttribute('src', '/api/uploads/a1b2c3d4.jpg')
  })

  it('shows the history and moves a report to the next status with a note', async () => {
    const user = userEvent.setup()
    renderWithProviders(<ReportsBoardPage />)

    await user.click(
      await within(await cardOf('SC-0918')).findByRole('button', { name: 'Szczegóły SC-0918' }),
    )
    const dialog = await screen.findByRole('dialog', { name: 'Szczegóły zgłoszenia' })
    expect(await within(dialog).findByText('Przekazano do serwisu')).toBeInTheDocument()
    expect(within(dialog).getByText('Nowe → W naprawie')).toBeInTheDocument()

    await user.type(within(dialog).getByLabelText('Notatka (opcjonalnie)'), 'Wymieniono linkę')
    await user.click(within(dialog).getByRole('button', { name: 'Rozwiąż' }))

    expect(await within(columnOf('Rozwiązane')).findByText('SC-0918')).toBeInTheDocument()
  })

  it('creates a manual service task from the "Nowe zlecenie" modal', async () => {
    const user = userEvent.setup()
    let sent: unknown
    server.use(
      http.post('/api/admin/tasks', async ({ request }) => {
        sent = await request.json()
        return HttpResponse.json({ id: 1 }, { status: 201 })
      }),
    )
    renderWithProviders(<ReportsBoardPage />)

    await user.click(await screen.findByRole('button', { name: 'Nowe zlecenie' }))
    const dialog = await screen.findByRole('dialog', { name: 'Nowe zlecenie serwisowe' })
    await user.type(within(dialog).getByLabelText('ID hulajnogi'), '311')
    await user.click(within(dialog).getByRole('button', { name: 'Utwórz zlecenie' }))

    await waitFor(() =>
      expect(sent).toEqual({ typ: 'bateria', priorytet: 'sredni', hulajnogaId: 311 }),
    )
    await waitFor(() =>
      expect(
        screen.queryByRole('dialog', { name: 'Nowe zlecenie serwisowe' }),
      ).not.toBeInTheDocument(),
    )
  })

  it('validates the scooter id before sending a task', async () => {
    const user = userEvent.setup()
    let sent = false
    server.use(
      http.post('/api/admin/tasks', () => {
        sent = true
        return HttpResponse.json({ id: 1 }, { status: 201 })
      }),
    )
    renderWithProviders(<ReportsBoardPage />)

    await user.click(await screen.findByRole('button', { name: 'Nowe zlecenie' }))
    const dialog = await screen.findByRole('dialog', { name: 'Nowe zlecenie serwisowe' })
    await user.click(within(dialog).getByRole('button', { name: 'Utwórz zlecenie' }))

    expect(await within(dialog).findByText('Podaj numer ID hulajnogi.')).toBeInTheDocument()
    expect(sent).toBe(false)
  })

  it('sends a relocation with scooter ids and the target zone', async () => {
    const user = userEvent.setup()
    let sent: unknown
    server.use(
      http.post('/api/admin/tasks', async ({ request }) => {
        sent = await request.json()
        return HttpResponse.json({ id: 1 }, { status: 201 })
      }),
    )
    renderWithProviders(<ReportsBoardPage />)

    await user.click(await screen.findByRole('button', { name: 'Nowe zlecenie' }))
    const dialog = await screen.findByRole('dialog', { name: 'Nowe zlecenie serwisowe' })
    await user.selectOptions(within(dialog).getByLabelText('Rodzaj zlecenia'), 'Relokacja')
    await user.type(within(dialog).getByLabelText('ID hulajnóg'), '3, 4')
    await within(dialog).findByRole('option', { name: 'Rynek Główny' })
    await user.selectOptions(within(dialog).getByLabelText('Strefa docelowa'), 'Rynek Główny')
    await user.click(within(dialog).getByRole('button', { name: 'Utwórz zlecenie' }))

    await waitFor(() =>
      expect(sent).toEqual({
        typ: 'relokacja',
        priorytet: 'sredni',
        hulajnogaIds: [3, 4],
        strefaDocelowaId: 1,
      }),
    )
  })
})
