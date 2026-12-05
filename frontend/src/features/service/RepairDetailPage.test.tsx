import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { stubViewport } from '../../test/viewport'
import type { DiagnosticEntry, RepairStatus } from '../../api/service/repairs'
import { loggedInAs } from '../../test/fixtures/auth'
import {
  diagnosticsFixture,
  repairHandlers,
  staffReportDetailFixture,
} from '../../test/fixtures/service/repairs'
import { renderApp } from '../../test/render'
import { server } from '../../test/server'
import { expectNoAxeViolations } from '../../test/a11y'

const DETAIL = '/serwis/naprawy/1182'

/** Records the PATCH bodies in the order they arrive. */
function recordPatches(status?: 'nowe' | 'przypisane' | 'w_naprawie' | 'rozwiazane') {
  const patches: { status: RepairStatus; notatka?: string }[] = []
  server.use(
    http.get('/api/reports/:id', () =>
      HttpResponse.json(staffReportDetailFixture(status ? { status } : {})),
    ),
    http.patch('/api/service/reports/:id', async ({ request }) => {
      const body = (await request.json()) as { status: RepairStatus; notatka?: string }
      patches.push(body)
      return HttpResponse.json(staffReportDetailFixture())
    }),
  )
  return patches
}

beforeEach(() => server.use(...loggedInAs('serwisant'), ...repairHandlers))

describe('RepairDetailPage – report and vehicle', () => {
  it('shows the vehicle card and the report preview', async () => {
    renderApp(DETAIL)

    expect(
      await screen.findByRole('heading', { name: 'SC-0311 · Scootify S2' }),
    ).toBeInTheDocument()
    expect(screen.getByText('W serwisie')).toBeInTheDocument()
    expect(screen.getByText('Online')).toBeInTheDocument()
    expect(screen.getByText('45%')).toBeInTheDocument()
    expect(screen.getByText('Zgłoszenie #Z-1182')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Uszkodzony hamulec' })).toBeInTheDocument()
    expect(screen.getByText('Pilne')).toBeInTheDocument()
    expect(
      screen.getByText(/„Tylny hamulec nie reaguje, hulajnoga hamuje tylko silnikiem.” — klient/),
    ).toBeInTheDocument()

    await expectNoAxeViolations()
  })

  it('shows the uploaded photo when the report has one', async () => {
    recordPatches()
    server.use(
      http.get('/api/reports/:id', () =>
        HttpResponse.json(staffReportDetailFixture({ zdjecie: '/api/uploads/abc.jpg' })),
      ),
    )
    renderApp(DETAIL)

    const photo = await screen.findByRole('img', { name: 'Zdjęcie zgłoszenia' })
    expect(photo.getAttribute('src')).toMatch(/\/api\/uploads\/abc\.jpg$/)
  })

  it('shows an error when the report cannot be loaded', async () => {
    renderApp('/serwis/naprawy/999')

    expect(await screen.findByText('Nie udało się pobrać zgłoszenia')).toBeInTheDocument()
  })
})

describe('RepairDetailPage – remote tests', () => {
  it('runs a test with a loading state and shows the OK chip', async () => {
    const user = userEvent.setup()
    const requested: string[] = []
    server.use(
      http.post('/api/service/scooters/311/tests', async ({ request }) => {
        const { test } = (await request.json()) as { test: DiagnosticEntry['test'] }
        requested.push(test)
        return HttpResponse.json({
          test,
          wynik: 'ok',
          komunikat: 'Test zaliczony.',
          wykonano: '2026-12-05T09:45:00',
        })
      }),
    )
    renderApp(DETAIL)
    await user.click(await screen.findByRole('button', { name: /Sygnał dźwiękowy/ }))

    expect(requested).toEqual(['sygnal'])
    expect(await screen.findByRole('button', { name: /Sygnał dźwiękowy\s*OK/ })).toBeInTheDocument()
  })

  it('shows the Błąd chip for a failed test', async () => {
    const user = userEvent.setup()
    renderApp(DETAIL)
    await user.click(await screen.findByRole('button', { name: /Czujnik hamulca/ }))

    expect(
      await screen.findByRole('button', { name: /Czujnik hamulca\s*Błąd/ }),
    ).toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent(
      'Czujnik hamulca: test nie został zaliczony.',
    )
  })

  it('adds the run to the history list', async () => {
    const user = userEvent.setup()
    const history: DiagnosticEntry[] = [...diagnosticsFixture]
    server.use(
      http.get('/api/service/scooters/311/tests', () =>
        HttpResponse.json({ elementy: history, strona: 1, liczba: 20, razem: history.length }),
      ),
      http.post('/api/service/scooters/311/tests', async ({ request }) => {
        const { test } = (await request.json()) as { test: DiagnosticEntry['test'] }
        history.unshift({
          id: 99,
          test,
          wynik: 'ok',
          serwisant: { id: 8, imieNazwisko: 'Adam Serwis' },
          wykonano: '2026-12-05T09:50:00',
        })
        return HttpResponse.json({
          test,
          wynik: 'ok',
          komunikat: '',
          wykonano: '2026-12-05T09:50:00',
        })
      }),
    )
    renderApp(DETAIL)
    const list = await screen.findByRole('list', { name: 'Historia testów' })
    expect(within(list).getAllByRole('listitem')).toHaveLength(2)

    await user.click(screen.getByRole('button', { name: /Światła/ }))

    await waitFor(() => expect(within(list).getAllByRole('listitem')).toHaveLength(3))
    expect(within(list).getAllByText('Światła')).toHaveLength(2)
  })

  it('says so when the scooter has no history yet', async () => {
    server.use(
      http.get('/api/service/scooters/311/tests', () =>
        HttpResponse.json({ elementy: [], strona: 1, liczba: 20, razem: 0 }),
      ),
    )
    renderApp(DETAIL)

    expect(await screen.findByText('Brak wykonanych testów.')).toBeInTheDocument()
  })

  it('shows an error when the test cannot be run', async () => {
    const user = userEvent.setup()
    server.use(
      http.post('/api/service/scooters/311/tests', () =>
        HttpResponse.json(
          { blad: { kod: 'BLAD_SERWERA', komunikat: 'Test chwilowo niedostępny.', pola: {} } },
          { status: 500 },
        ),
      ),
    )
    renderApp(DETAIL)
    await user.click(await screen.findByRole('button', { name: /Blokada koła/ }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Test chwilowo niedostępny.')
  })
})

describe('RepairDetailPage – repair stepper', () => {
  it('starts on the next step of the report: W naprawie for an assigned report', async () => {
    renderApp(DETAIL)

    expect(await screen.findByRole('radio', { name: 'W naprawie' })).toBeChecked()
    expect(screen.getByRole('radio', { name: 'Przyjęte' })).toBeDisabled()
  })

  it('saves the steps in order and returns to the list after Naprawione', async () => {
    const user = userEvent.setup()
    const patches = recordPatches('przypisane')
    renderApp(DETAIL)

    await user.click(await screen.findByRole('radio', { name: 'Naprawione' }))
    await user.type(screen.getByLabelText(/Notatka/), 'Wymieniono klocki')
    await user.click(screen.getByRole('button', { name: 'Zapisz status naprawy' }))

    expect(await screen.findByText('Naprawa zgłoszenia Z-1182 zakończona.')).toBeInTheDocument()
    expect(patches).toEqual([
      { status: 'w_naprawie' },
      { status: 'naprawione', notatka: 'Wymieniono klocki' },
    ])
    expect(screen.getByRole('heading', { name: 'Naprawy' })).toBeInTheDocument()
  })

  it('accepts a new report first with Przyjęte', async () => {
    const user = userEvent.setup()
    const patches = recordPatches('nowe')
    renderApp(DETAIL)

    expect(await screen.findByRole('radio', { name: 'Przyjęte' })).toBeChecked()
    await user.click(screen.getByRole('button', { name: 'Zapisz status naprawy' }))

    expect(await screen.findByText('Status naprawy zapisany.')).toBeInTheDocument()
    expect(patches).toEqual([{ status: 'przyjete' }])
  })

  it('sends only the step after W naprawie when moving on', async () => {
    const user = userEvent.setup()
    const patches = recordPatches('w_naprawie')
    renderApp(DETAIL)

    expect(await screen.findByRole('radio', { name: 'Naprawione' })).toBeChecked()
    await user.click(screen.getByRole('button', { name: 'Zapisz status naprawy' }))

    await waitFor(() => expect(patches).toEqual([{ status: 'naprawione' }]))
  })

  it('shows the error of a refused step and keeps the note', async () => {
    const user = userEvent.setup()
    recordPatches('przypisane')
    server.use(
      http.patch('/api/service/reports/:id', () =>
        HttpResponse.json(
          { blad: { kod: 'KONFLIKT', komunikat: 'Zgłoszenie jest już zakończone.', pola: {} } },
          { status: 409 },
        ),
      ),
    )
    renderApp(DETAIL)

    await user.type(await screen.findByLabelText(/Notatka/), 'Uwaga')
    await user.click(screen.getByRole('button', { name: 'Zapisz status naprawy' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Zgłoszenie jest już zakończone.')
    expect(screen.getByLabelText(/Notatka/)).toHaveValue('Uwaga')
  })

  it('shows a finished repair without the stepper', async () => {
    recordPatches('rozwiazane')
    renderApp(DETAIL)

    expect(await screen.findByText('Naprawa zakończona')).toBeInTheDocument()
    expect(screen.queryByRole('radio', { name: 'Naprawione' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Zapisz status naprawy' })).not.toBeInTheDocument()
  })
})

describe('RepairDetailPage – desktop (lg)', () => {
  beforeEach(() => stubViewport(true))
  afterEach(() => vi.unstubAllGlobals())

  it('shows the report and the remote tests and the repair stepper side by side', async () => {
    renderApp(DETAIL)

    expect(await screen.findByRole('heading', { name: 'Testy zdalne' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Status naprawy' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Uszkodzony hamulec' })).toBeInTheDocument()
  })

  it('has no axe violations', async () => {
    renderApp(DETAIL)

    await screen.findByRole('heading', { name: 'Status naprawy' })
    await expectNoAxeViolations()
  })
})
