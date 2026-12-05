import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { AdminScooter } from '../../api/admin/dashboard'
import { apiError, loggedInAs } from '../../test/fixtures/auth'
import { pageOf } from '../../test/fixtures/catalog'
import {
  adminDashboardHandlers,
  adminScootersFixture,
  adminScooterFixture,
  dashboardFixture,
  reportFromDashboard,
} from '../../test/fixtures/admin/dashboard'
import { renderApp } from '../../test/render'
import { server } from '../../test/server'
import { formatDashboardDate, toIsoDay } from './dashboard/format'
import { expectNoAxeViolations } from '../../test/a11y'

vi.mock('react-leaflet', () => import('../../test/mockReactLeaflet'))

beforeEach(() => {
  server.use(...loggedInAs('administrator'), ...adminDashboardHandlers)
})

/** Renders `/admin` and waits until the dashboard data is on screen. */
async function renderDashboard() {
  const rendered = renderApp('/admin')
  await screen.findByRole('heading', { name: 'Dashboard' })
  await screen.findByRole('region', { name: 'Wskaźniki' })
  return rendered
}

const kpiSection = () => screen.getByRole('region', { name: 'Wskaźniki' })
const statusSection = () => screen.getByRole('region', { name: 'Statusy floty' })
const reportsSection = () => screen.getByRole('region', { name: 'Bieżące zgłoszenia' })
const mapSection = () => screen.getByRole('region', { name: 'Mapa floty — na żywo' })

/** Pin buttons carry the scooter code in their accessible name ("Hulajnoga SC-0427, bateria 82%"). */
const pinFor = (kodQr: string) => screen.queryByRole('button', { name: new RegExp(kodQr) })

describe('DashboardPage – header', () => {
  it('shows today’s date, the search box and the daily CSV report link', async () => {
    await renderDashboard()
    expect(screen.getByText(formatDashboardDate(new Date()))).toBeInTheDocument()
    expect(screen.getByRole('searchbox', { name: 'Szukaj hulajnogi' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Powiadomienia' })).toBeInTheDocument()

    const today = toIsoDay(new Date())
    expect(screen.getByRole('link', { name: 'Raport dzienny' })).toHaveAttribute(
      'href',
      `/api/admin/rentals.csv?od=${today}&do=${today}`,
    )

    await expectNoAxeViolations()
  })

  it('search submits to the fleet page with the query', async () => {
    const { router } = await renderDashboard()
    await userEvent.type(
      screen.getByRole('searchbox', { name: 'Szukaj hulajnogi' }),
      ' SC-0311 {Enter}',
    )
    await waitFor(() =>
      expect(router.state.location.pathname + router.state.location.search).toBe(
        '/admin/flota?q=SC-0311',
      ),
    )
  })
})

describe('DashboardPage – KPI tiles', () => {
  it('formats the counters, the revenue and the deltas', async () => {
    await renderDashboard()
    const kpis = within(kpiSection())

    expect(kpis.getByText('184')).toBeInTheDocument()
    expect(kpis.getByText('862')).toBeInTheDocument()
    expect(kpis.getByText('47')).toBeInTheDocument()
    expect(kpis.getByText('93')).toBeInTheDocument()
    expect(kpis.getByText(/^18\s420\szł$/)).toBeInTheDocument()

    expect(kpis.getByText('73% floty')).toBeInTheDocument()
    expect(kpis.getByText('8 nowych dziś')).toBeInTheDocument()
    expect(kpis.getByText('23 krytyczne')).toBeInTheDocument()
    expect(kpis.getByText('+6,4%')).toBeInTheDocument()
  })

  it('omits the share deltas and the revenue delta when there is nothing to compare', async () => {
    server.use(
      http.get('/api/admin/dashboard', () =>
        HttpResponse.json(
          dashboardFixture({
            kpi: { ...dashboardFixture().kpi, przychodWczoraj: 0, noweZgloszeniaDzis: 0 },
            rozkladStatusow: dashboardFixture().rozkladStatusow.map((row) => ({
              ...row,
              liczba: 0,
            })),
          }),
        ),
      ),
    )
    await renderDashboard()
    const kpis = within(kpiSection())
    expect(kpis.queryByText(/% floty/)).not.toBeInTheDocument()
    expect(kpis.queryByText(/^[+−]\d/)).not.toBeInTheDocument()
    expect(kpis.getByText('0 nowych dziś')).toBeInTheDocument()
  })
})

describe('DashboardPage – status distribution', () => {
  it('draws the stacked bar in proportion to each status count', async () => {
    await renderDashboard()
    const total = 862 + 2 + 184 + 93 + 47

    const width = (status: string) =>
      parseFloat(screen.getByTestId(`status-segment-${status}`).style.width)

    expect(width('dostepna')).toBeCloseTo((862 / total) * 100, 2)
    expect(width('w_uzyciu')).toBeCloseTo((184 / total) * 100, 2)
    expect(width('do_naladowania')).toBeCloseTo((93 / total) * 100, 2)
    expect(width('w_serwisie')).toBeCloseTo((47 / total) * 100, 2)
    const sum = ['dostepna', 'zarezerwowana', 'w_uzyciu', 'do_naladowania', 'w_serwisie'].reduce(
      (acc, status) => acc + width(status),
      0,
    )
    expect(sum).toBeCloseTo(100, 3)

    const legend = within(statusSection())
    expect(legend.getByText('Dostępne')).toBeInTheDocument()
    expect(legend.getByText('862')).toBeInTheDocument()
    expect(legend.getByText('W serwisie')).toBeInTheDocument()
    expect(legend.getByText('47')).toBeInTheDocument()
  })

  it('leaves every segment empty when the fleet has no scooters', async () => {
    server.use(
      http.get('/api/admin/dashboard', () =>
        HttpResponse.json(
          dashboardFixture({
            rozkladStatusow: dashboardFixture().rozkladStatusow.map((row) => ({
              ...row,
              liczba: 0,
            })),
          }),
        ),
      ),
    )
    await renderDashboard()
    expect(screen.getByTestId('status-segment-dostepna').style.width).toBe('0%')
  })
})

describe('DashboardPage – live fleet map', () => {
  it('shows every scooter with a pin variant matching its status', async () => {
    await renderDashboard()
    expect(await screen.findByRole('button', { name: /SC-0427/ })).toBeInTheDocument()

    expect(pinFor('SC-0427')?.innerHTML).toContain('scootify-glyph--available')
    expect(pinFor('SC-0311')?.innerHTML).toContain('scootify-glyph--inUse')
    expect(pinFor('SC-0158')?.innerHTML).toContain('scootify-glyph--reserved')
    expect(pinFor('SC-0872')?.innerHTML).toContain('scootify-glyph--lowBattery')
    expect(pinFor('SC-0125')?.innerHTML).toContain('scootify-glyph--fault')
    expect(pinFor('SC-0640')?.innerHTML).toContain('scootify-glyph--lowBattery')
  })

  it('"Usterki" keeps scooters in service or with an open report', async () => {
    await renderDashboard()
    await screen.findByRole('button', { name: /SC-0427/ })
    const usterki = screen.getByRole('button', { name: 'Usterki' })

    await userEvent.click(usterki)
    expect(usterki).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByRole('button', { name: 'Wszystkie' })).toHaveAttribute(
      'aria-pressed',
      'false',
    )
    expect(pinFor('SC-0125')).toBeInTheDocument()
    expect(pinFor('SC-0500')).toBeInTheDocument()
    expect(pinFor('SC-0427')).not.toBeInTheDocument()
    expect(pinFor('SC-0640')).not.toBeInTheDocument()
  })

  it('"Bateria < 20%" keeps only low-battery scooters, and "Wszystkie" brings every pin back', async () => {
    await renderDashboard()
    await screen.findByRole('button', { name: /SC-0427/ })

    await userEvent.click(screen.getByRole('button', { name: 'Bateria < 20%' }))
    expect(pinFor('SC-0872')).toBeInTheDocument()
    expect(pinFor('SC-0640')).toBeInTheDocument()
    expect(pinFor('SC-0311')).not.toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Wszystkie' }))
    expect(pinFor('SC-0311')).toBeInTheDocument()
    expect(pinFor('SC-0427')).toBeInTheDocument()
  })

  it('says so when a filter matches nothing', async () => {
    server.use(
      http.get('/api/admin/scooters', () =>
        HttpResponse.json(pageOf<AdminScooter>([adminScooterFixture({ bateria: 90 })])),
      ),
    )
    await renderDashboard()
    await screen.findByRole('button', { name: /SC-0427/ })
    await userEvent.click(screen.getByRole('button', { name: 'Usterki' }))
    expect(screen.getByText('Brak hulajnóg dla wybranego filtra.')).toBeInTheDocument()
  })

  it('polls the fleet every 10 seconds', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    try {
      let calls = 0
      server.use(
        http.get('/api/admin/scooters', () => {
          calls += 1
          return HttpResponse.json(pageOf(adminScootersFixture))
        }),
      )
      await renderDashboard()
      await screen.findByRole('button', { name: /SC-0427/ })
      const initial = calls

      await vi.advanceTimersByTimeAsync(10_000)
      await waitFor(() => expect(calls).toBeGreaterThan(initial))
    } finally {
      vi.useRealTimers()
    }
  })

  it('shows an error in the map card without hiding the rest of the dashboard', async () => {
    server.use(http.get('/api/admin/scooters', () => apiError(500, 'BLAD_SERWERA', 'Błąd')))
    await renderDashboard()
    expect(await within(mapSection()).findByRole('alert')).toHaveTextContent(
      'Nie udało się wczytać mapy',
    )
    expect(within(kpiSection()).getByText('184')).toBeInTheDocument()
  })
})

describe('DashboardPage – current reports', () => {
  it('lists the reports with their priority and links to the board', async () => {
    await renderDashboard()
    const reports = within(reportsSection())

    const first = reports.getByRole('link', { name: /SC-0311 · Uszkodzony hamulec/ })
    expect(first).toHaveAttribute('href', '/admin/zgloszenia?zgloszenie=7')
    expect(within(first).getByText('Pilne')).toBeInTheDocument()
    expect(reports.getByRole('link', { name: /SC-0872 · Rozładowana bateria/ })).toBeInTheDocument()
    expect(reports.getAllByText('Średni')).toHaveLength(2)
    expect(reports.getByText('Niski')).toBeInTheDocument()
    expect(reports.getAllByText(/temu$/)).toHaveLength(4)

    expect(reports.getByRole('link', { name: 'Wszystkie →' })).toHaveAttribute(
      'href',
      '/admin/zgloszenia',
    )
  })

  it('shows an empty state when nothing is open', async () => {
    server.use(
      http.get('/api/admin/dashboard', () =>
        HttpResponse.json(dashboardFixture({ biezaceZgloszenia: [] })),
      ),
    )
    await renderDashboard()
    expect(within(reportsSection()).getByText('Brak bieżących zgłoszeń')).toBeInTheDocument()
    expect(within(reportsSection()).queryByRole('link', { name: /SC-/ })).not.toBeInTheDocument()
  })

  it('renders exactly the reports the endpoint returns', async () => {
    server.use(
      http.get('/api/admin/dashboard', () =>
        HttpResponse.json(
          dashboardFixture({
            biezaceZgloszenia: [
              reportFromDashboard({ id: 9, hulajnoga: { id: 9, kodQr: 'SC-0999' } }),
            ],
          }),
        ),
      ),
    )
    await renderDashboard()
    expect(within(reportsSection()).getAllByRole('link', { name: /SC-/ })).toHaveLength(1)
  })
})

describe('DashboardPage – errors', () => {
  it('shows an error with retry when the dashboard fails, and recovers on retry', async () => {
    let fail = true
    server.use(
      http.get('/api/admin/dashboard', () => {
        if (fail) return apiError(500, 'BLAD_SERWERA', 'Błąd')
        return HttpResponse.json(dashboardFixture())
      }),
    )
    renderApp('/admin')
    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('Nie udało się pobrać danych pulpitu')

    fail = false
    await userEvent.click(within(alert).getByRole('button', { name: 'Spróbuj ponownie' }))
    expect(await within(kpiSection()).findByText('184')).toBeInTheDocument()
  })
})
