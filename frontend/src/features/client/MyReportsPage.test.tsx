import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { beforeEach, describe, expect, it } from 'vitest'
import { pageOf } from '../../test/fixtures/catalog'
import { reportFixture, reportHandlers, reportsFixture } from '../../test/fixtures/reports'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import MyReportsPage from './MyReportsPage'
import { expectNoAxeViolations } from '../../test/a11y'

beforeEach(() => server.use(...reportHandlers))

describe('MyReportsPage', () => {
  it('lists my reports with status and priority badges', async () => {
    renderWithProviders(<MyReportsPage />)

    const items = await screen.findAllByRole('listitem')
    expect(items).toHaveLength(reportsFixture.length)
    const first = within(items[0])
    expect(first.getByText('SC-0427')).toBeInTheDocument()
    expect(first.getByText('Uszkodzony hamulec')).toBeInTheDocument()
    expect(first.getByText('Hamulec nie reaguje')).toBeInTheDocument()
    expect(first.getByText('Nowe')).toBeInTheDocument()
    expect(first.getByText('Pilne')).toBeInTheDocument()
    expect(first.getByText('12.11.2026, 09:05')).toBeInTheDocument()
    expect(within(items[1]).getByText('W naprawie')).toBeInTheDocument()
    expect(within(items[2]).getByText('Rozwiązane')).toBeInTheDocument()
    expect(within(items[2]).getByRole('link', { name: 'Zobacz zdjęcie' })).toHaveAttribute(
      'href',
      '/api/uploads/a1b2c3d4.jpg',
    )

    await expectNoAxeViolations()
  })

  it('shows an empty state with a link to the report form', async () => {
    server.use(http.get('/api/me/reports', () => HttpResponse.json(pageOf([]))))
    renderWithProviders(<MyReportsPage />)

    expect(await screen.findByText('Nie masz jeszcze zgłoszeń')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Zgłoś usterkę' })).toHaveAttribute(
      'href',
      '/app/zglos-usterke',
    )
  })

  it('shows an error state and retries', async () => {
    let fail = true
    server.use(
      http.get('/api/me/reports', () =>
        fail
          ? HttpResponse.json(
              { blad: { kod: 'BLAD_SERWERA', komunikat: 'x', pola: {} } },
              { status: 500 },
            )
          : HttpResponse.json(pageOf([reportFixture()])),
      ),
    )
    const user = userEvent.setup()
    renderWithProviders(<MyReportsPage />)

    expect(await screen.findByText('Nie udało się pobrać zgłoszeń.')).toBeInTheDocument()
    fail = false
    await user.click(screen.getByRole('button', { name: 'Spróbuj ponownie' }))
    expect(await screen.findByText('SC-0427')).toBeInTheDocument()
  })

  it('requests the next page from the pager', async () => {
    const requested: string[] = []
    server.use(
      http.get('/api/me/reports', ({ request }) => {
        const strona = Number(new URL(request.url).searchParams.get('strona'))
        requested.push(String(strona))
        return HttpResponse.json({
          elementy: [reportFixture({ id: strona })],
          strona,
          liczba: 20,
          razem: 45,
        })
      }),
    )
    const user = userEvent.setup()
    renderWithProviders(<MyReportsPage />)
    await screen.findByText('SC-0427')
    await user.click(screen.getByRole('button', { name: 'Strona 2' }))

    await screen.findByRole('button', { name: 'Strona 2', current: 'page' })
    expect(requested).toEqual(['1', '2'])
  })
})
