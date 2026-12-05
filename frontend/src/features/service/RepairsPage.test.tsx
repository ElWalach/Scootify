import { screen, within } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { beforeEach, describe, expect, it } from 'vitest'
import { loggedInAs } from '../../test/fixtures/auth'
import { pageOf } from '../../test/fixtures/catalog'
import { repairHandlers, staffReportFixture } from '../../test/fixtures/service/repairs'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import RepairsPage from './RepairsPage'
import { expectNoAxeViolations } from '../../test/a11y'

beforeEach(() => server.use(...loggedInAs('serwisant'), ...repairHandlers))

describe('RepairsPage – groups', () => {
  it('lists the new unassigned reports and my reports, grouped by status', async () => {
    renderWithProviders(<RepairsPage />, { route: '/serwis/naprawy' })

    const newGroup = await screen.findByRole('list', { name: 'Nowe' })
    expect(within(newGroup).getByText('Opona', { exact: false })).toBeInTheDocument()
    const mineGroup = screen.getByRole('list', { name: 'Przypisane do mnie' })
    expect(within(mineGroup).getByText('Uszkodzony hamulec')).toBeInTheDocument()
    expect(screen.queryByRole('list', { name: 'W naprawie' })).not.toBeInTheDocument()

    await expectNoAxeViolations()
  })

  it('asks for my reports by my user id and for the new ones by status', async () => {
    const requested: URL[] = []
    server.use(
      http.get('/api/reports', ({ request }) => {
        requested.push(new URL(request.url))
        return HttpResponse.json(pageOf([]))
      }),
    )
    renderWithProviders(<RepairsPage />, { route: '/serwis/naprawy' })
    await screen.findByText('Brak napraw')

    const przypisany = requested.find((url) => url.searchParams.has('przypisany'))
    const nowe = requested.find((url) => url.searchParams.get('status') === 'nowe')
    expect(przypisany?.searchParams.get('przypisany')).toBe('8')
    expect(nowe).toBeDefined()
    expect(nowe?.searchParams.has('przypisany')).toBe(false)
  })

  it('links every row to its repair screen', async () => {
    renderWithProviders(<RepairsPage />, { route: '/serwis/naprawy' })

    const link = await screen.findByRole('link', { name: /Uszkodzony hamulec, Z-1182, SC-0311/ })
    expect(link).toHaveAttribute('href', '/serwis/naprawy/1182')
  })
})

describe('RepairsPage – empty and error states', () => {
  it('says so when there is nothing to repair', async () => {
    server.use(http.get('/api/reports', () => HttpResponse.json(pageOf([]))))
    renderWithProviders(<RepairsPage />, { route: '/serwis/naprawy' })

    expect(await screen.findByText('Brak napraw')).toBeInTheDocument()
  })

  it('shows an error with a retry when the list cannot be loaded', async () => {
    server.use(
      http.get('/api/reports', () =>
        HttpResponse.json(
          { blad: { kod: 'BLAD_SERWERA', komunikat: 'x', pola: {} } },
          { status: 500 },
        ),
      ),
    )
    renderWithProviders(<RepairsPage />, { route: '/serwis/naprawy' })

    expect(await screen.findByText('Nie udało się pobrać napraw')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Spróbuj ponownie' })).toBeInTheDocument()
  })

  it('counts a group by its rows', async () => {
    server.use(
      http.get('/api/reports', ({ request }) => {
        const status = new URL(request.url).searchParams.get('status')
        const rows =
          status === 'nowe' ? [staffReportFixture({ id: 1, status: 'nowe', przypisany: null })] : []
        return HttpResponse.json(pageOf(rows))
      }),
    )
    renderWithProviders(<RepairsPage />, { route: '/serwis/naprawy' })

    expect(await screen.findByRole('heading', { name: /Nowe \(1\)/ })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: /Przypisane do mnie/ })).not.toBeInTheDocument()
  })
})
