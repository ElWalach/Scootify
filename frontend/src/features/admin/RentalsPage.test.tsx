import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { beforeEach, describe, expect, it } from 'vitest'
import type { Rental } from '../../api/admin/rentals'
import { rentalFixture, rentalsFixture } from '../../test/fixtures/admin/rentals'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import RentalsPage from './RentalsPage'
import { expectNoAxeViolations } from '../../test/a11y'

/** Query strings of every list request the page made, in order. */
let requests: URLSearchParams[] = []
/** What the default list handler returns (tests override it to shape the page). */
let items: Rental[] = []
let total = 0

beforeEach(() => {
  requests = []
  items = rentalsFixture
  total = rentalsFixture.length
  server.use(
    http.get('/api/admin/rentals', ({ request }) => {
      const params = new URL(request.url).searchParams
      requests.push(params)
      return HttpResponse.json({
        elementy: items,
        strona: Number(params.get('strona') ?? 1),
        liczba: 20,
        razem: total,
      })
    }),
  )
})

const lastRequest = () => requests.at(-1)

describe('RentalsPage', () => {
  it('lists rides with number, client, vehicle, duration, amount and status', async () => {
    renderWithProviders(<RentalsPage />, { route: '/admin/wypozyczenia' })

    const rows = await screen.findAllByRole('row')
    // rows[0] is the header
    const finished = within(rows[1])
    expect(finished.getByText('W-000931')).toBeInTheDocument()
    expect(finished.getByText('Jan Kowalski')).toBeInTheDocument()
    expect(finished.getByText('SC-0427')).toBeInTheDocument()
    expect(finished.getByText('16.11.2026, 08:12')).toBeInTheDocument()
    expect(finished.getByText('14 min')).toBeInTheDocument()
    expect(finished.getByText('11,25 zł')).toBeInTheDocument()
    expect(finished.getByText('Zakończone')).toBeInTheDocument()

    const active = within(rows[2])
    expect(active.getByText('w toku')).toBeInTheDocument()
    expect(active.getByText('—')).toBeInTheDocument()
    expect(active.getByText('Aktywne')).toBeInTheDocument()

    expect(within(rows[4]).getByText('Nieopłacone')).toBeInTheDocument()
    expect(within(rows[5]).getByText('Anulowane')).toBeInTheDocument()
    expect(within(rows[5]).getByText('0,00 zł')).toBeInTheDocument()

    await expectNoAxeViolations()
  })

  it('sends the status chip as a filter, marks it pressed and writes it to the URL', async () => {
    const user = userEvent.setup()
    const { router } = renderWithProviders(<RentalsPage />, { route: '/admin/wypozyczenia' })
    await screen.findAllByRole('row')
    expect(lastRequest()?.get('status')).toBeNull()
    expect(screen.getByRole('button', { name: 'Wszystkie' })).toHaveAttribute(
      'aria-pressed',
      'true',
    )

    await user.click(screen.getByRole('button', { name: 'Nieopłacone' }))

    await waitFor(() => expect(lastRequest()?.get('status')).toBe('nieoplacony'))
    expect(screen.getByRole('button', { name: 'Nieopłacone' })).toHaveAttribute(
      'aria-pressed',
      'true',
    )
    expect(screen.getByRole('button', { name: 'Wszystkie' })).toHaveAttribute(
      'aria-pressed',
      'false',
    )
    expect(router.state.location.search).toBe('?status=nieoplacony')
  })

  it('reads filters, sort and page from the URL and drops invalid values', async () => {
    renderWithProviders(<RentalsPage />, {
      route: '/admin/wypozyczenia?status=bogus&sort=nope&od=2026-02-30&strona=3&q=%20anna%20',
    })
    await screen.findAllByRole('row')

    expect(lastRequest()?.get('status')).toBeNull()
    expect(lastRequest()?.get('sort')).toBeNull()
    expect(lastRequest()?.get('od')).toBeNull()
    expect(lastRequest()?.get('strona')).toBe('3')
    expect(lastRequest()?.get('q')).toBe('anna')
    expect(screen.getByRole('button', { name: 'Wszystkie' })).toHaveAttribute(
      'aria-pressed',
      'true',
    )
  })

  it('searches on submit, puts the text in the URL and in the CSV link', async () => {
    const user = userEvent.setup()
    const { router } = renderWithProviders(<RentalsPage />, { route: '/admin/wypozyczenia' })
    await screen.findAllByRole('row')

    await user.type(screen.getByRole('searchbox', { name: 'Szukaj wypożyczeń' }), 'anna{Enter}')

    await waitFor(() => expect(lastRequest()?.get('q')).toBe('anna'))
    expect(router.state.location.search).toBe('?q=anna')
    expect(screen.getByRole('link', { name: 'Eksport CSV' })).toHaveAttribute(
      'href',
      '/api/admin/rentals.csv?q=anna',
    )
  })

  it('sorts by a column header and flips the direction on the next click', async () => {
    const user = userEvent.setup()
    renderWithProviders(<RentalsPage />, { route: '/admin/wypozyczenia' })
    await screen.findAllByRole('row')
    // Default ordering of the API is newest first.
    expect(screen.getByRole('columnheader', { name: 'START' })).toHaveAttribute(
      'aria-sort',
      'descending',
    )

    await user.click(screen.getByRole('button', { name: 'KWOTA' }))
    await waitFor(() => expect(lastRequest()?.get('sort')).toBe('-koszt'))
    expect(screen.getByRole('columnheader', { name: 'KWOTA' })).toHaveAttribute(
      'aria-sort',
      'descending',
    )

    await user.click(screen.getByRole('button', { name: 'KWOTA' }))
    await waitFor(() => expect(lastRequest()?.get('sort')).toBe('koszt'))
    expect(screen.getByRole('columnheader', { name: 'KWOTA' })).toHaveAttribute(
      'aria-sort',
      'ascending',
    )
    expect(screen.getByRole('columnheader', { name: 'CZAS' })).toHaveAttribute('aria-sort', 'none')
  })

  it('pages with the pager and shows the range of rows on the page', async () => {
    total = 45
    const user = userEvent.setup()
    const { router } = renderWithProviders(<RentalsPage />, { route: '/admin/wypozyczenia' })
    expect(await screen.findByText('Pokazano 1–20 z 45 zamówień')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Strona 2' }))

    await waitFor(() => expect(lastRequest()?.get('strona')).toBe('2'))
    expect(lastRequest()?.get('liczba')).toBe('20')
    expect(await screen.findByText('Pokazano 21–40 z 45 zamówień')).toBeInTheDocument()
    expect(router.state.location.search).toBe('?strona=2')
  })

  it('builds the CSV export link from the current filters', async () => {
    const user = userEvent.setup()
    renderWithProviders(<RentalsPage />, { route: '/admin/wypozyczenia' })
    await screen.findAllByRole('row')
    expect(screen.getByRole('link', { name: 'Eksport CSV' })).toHaveAttribute(
      'href',
      '/api/admin/rentals.csv',
    )

    await user.click(screen.getByRole('button', { name: 'Zakończone' }))
    await user.type(screen.getByRole('searchbox', { name: 'Szukaj wypożyczeń' }), 'Kowalski{Enter}')
    fireEvent.change(screen.getByLabelText('Data od'), { target: { value: '2026-11-01' } })

    await waitFor(() => expect(lastRequest()?.get('od')).toBe('2026-11-01'))
    expect(screen.getByRole('link', { name: 'Eksport CSV' })).toHaveAttribute(
      'href',
      '/api/admin/rentals.csv?status=zakonczony&q=Kowalski&od=2026-11-01',
    )
  })

  it('sends the date range and does not call the API for an inverted range', async () => {
    renderWithProviders(<RentalsPage />, { route: '/admin/wypozyczenia' })
    await screen.findAllByRole('row')

    fireEvent.change(screen.getByLabelText('Data od'), { target: { value: '2026-11-20' } })
    await waitFor(() => expect(lastRequest()?.get('od')).toBe('2026-11-20'))
    const before = requests.length

    fireEvent.change(screen.getByLabelText('Data do'), { target: { value: '2026-11-10' } })

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Data „do” nie może być wcześniejsza niż „od”.',
    )
    expect(requests).toHaveLength(before)

    fireEvent.change(screen.getByLabelText('Data do'), { target: { value: '2026-11-25' } })
    await waitFor(() => expect(lastRequest()?.get('do')).toBe('2026-11-25'))
    expect(lastRequest()?.get('od')).toBe('2026-11-20')
  })

  it('shows an empty state and clears the filters from it', async () => {
    items = []
    total = 0
    const user = userEvent.setup()
    const { router } = renderWithProviders(<RentalsPage />, {
      route: '/admin/wypozyczenia?status=anulowany',
    })

    expect(await screen.findByText('Brak wypożyczeń')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Wyczyść filtry' }))

    await waitFor(() => expect(lastRequest()?.get('status')).toBeNull())
    expect(router.state.location.search).toBe('')
  })

  it('shows an error state and retries', async () => {
    let fail = true
    server.use(
      http.get('/api/admin/rentals', () =>
        fail
          ? HttpResponse.json(
              { blad: { kod: 'BLAD_SERWERA', komunikat: 'x', pola: {} } },
              { status: 500 },
            )
          : HttpResponse.json({ elementy: [rentalFixture()], strona: 1, liczba: 20, razem: 1 }),
      ),
    )
    const user = userEvent.setup()
    renderWithProviders(<RentalsPage />, { route: '/admin/wypozyczenia' })

    expect(await screen.findByText('Nie udało się pobrać wypożyczeń.')).toBeInTheDocument()
    fail = false
    await user.click(screen.getByRole('button', { name: 'Spróbuj ponownie' }))
    expect(await screen.findByText('W-000931')).toBeInTheDocument()
  })
})
