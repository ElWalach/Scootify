import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { describe, expect, it, vi } from 'vitest'
import { catalogHandlers, pageOf, scootersFixture } from '../../test/fixtures/catalog'
import { renderApp } from '../../test/render'
import { server } from '../../test/server'
import { expectNoAxeViolations } from '../../test/a11y'

vi.mock('react-leaflet', () => import('../../test/mockReactLeaflet'))

const available = scootersFixture.filter((s) => s.status === 'dostepna')

function useCatalog(onScooters?: (url: URL) => void) {
  server.use(
    http.get('/api/scooters', ({ request }) => {
      const url = new URL(request.url)
      onScooters?.(url)
      return HttpResponse.json(pageOf(available))
    }),
    ...catalogHandlers,
  )
}

describe('GuestMapPage', () => {
  it('requests available scooters and shows the count, pins, legend and zones', async () => {
    let url: URL | undefined
    useCatalog((u) => (url = u))
    renderApp('/mapa')

    expect(await screen.findByText(`Dostępne teraz: ${available.length}`)).toBeInTheDocument()
    expect(url?.searchParams.get('status')).toBe('dostepna')
    expect(url?.searchParams.get('liczba')).toBe('100')
    expect(url?.searchParams.has('bateriaOd')).toBe(false)
    expect(screen.getAllByRole('button', { name: 'Hulajnoga dostępna' })).toHaveLength(
      available.length,
    )
    expect(screen.getByRole('heading', { level: 1, name: 'Mapa hulajnóg' })).toBeInTheDocument()
    const legend = screen.getByRole('region', { name: 'Legenda' })
    expect(within(legend).getByText(`Dostępna (${available.length})`)).toBeInTheDocument()
    await waitFor(() => expect(screen.getAllByTestId('zone')).toHaveLength(2))

    await expectNoAxeViolations()
  })

  it('sends bateriaOd=50 when the battery filter is on, and back off for "Wszystkie"', async () => {
    const urls: URL[] = []
    useCatalog((u) => urls.push(u))
    renderApp('/mapa')
    await screen.findByText(/Dostępne teraz: \d/)

    await userEvent.click(screen.getByRole('button', { name: 'Bateria > 50%' }))
    await waitFor(() => expect(urls.at(-1)?.searchParams.get('bateriaOd')).toBe('50'))
    expect(screen.getByRole('button', { name: 'Bateria > 50%' })).toHaveAttribute(
      'aria-pressed',
      'true',
    )

    await userEvent.click(screen.getByRole('button', { name: 'Wszystkie' }))
    await waitFor(() => expect(urls.at(-1)?.searchParams.has('bateriaOd')).toBe(false))
  })

  it('hides zones with the toggle', async () => {
    useCatalog()
    renderApp('/mapa')
    await waitFor(() => expect(screen.getAllByTestId('zone')).toHaveLength(2))
    await userEvent.click(screen.getByRole('checkbox', { name: 'Pokaż strefy' }))
    expect(screen.queryAllByTestId('zone')).toHaveLength(0)
  })

  it('opens a login prompt when a pin is clicked, with links for guests', async () => {
    useCatalog()
    renderApp('/mapa')
    const pins = await screen.findAllByRole('button', { name: 'Hulajnoga dostępna' })
    expect(screen.queryByRole('region', { name: 'Zaloguj się, aby wypożyczyć' })).toBeNull()

    await userEvent.click(pins[0])
    const prompt = screen.getByRole('region', { name: 'Zaloguj się, aby wypożyczyć' })
    expect(within(prompt).getByRole('link', { name: 'Zaloguj się' })).toHaveAttribute(
      'href',
      '/logowanie?next=/app',
    )
    expect(within(prompt).getByRole('link', { name: 'Załóż konto' })).toHaveAttribute(
      'href',
      '/rejestracja',
    )

    await userEvent.click(within(prompt).getByRole('button', { name: 'Zamknij' }))
    expect(screen.queryByRole('region', { name: 'Zaloguj się, aby wypożyczyć' })).toBeNull()
  })

  it('never renders scooter ids or exact battery levels', async () => {
    useCatalog()
    const { container } = renderApp('/mapa')
    const pins = await screen.findAllByRole('button', { name: 'Hulajnoga dostępna' })
    await userEvent.click(pins[0])

    expect(container.innerHTML).not.toMatch(/SC-\d/)
    expect(container.innerHTML).not.toMatch(/\b(82|64|91)\s?%/)
    expect(screen.queryByRole('button', { name: /wypożycz/i })).toBeNull()
  })

  it('shows an empty state when no scooters are available', async () => {
    server.use(http.get('/api/scooters', () => HttpResponse.json(pageOf([]))))
    renderApp('/mapa')
    expect(await screen.findByText('Brak dostępnych hulajnóg')).toBeInTheDocument()
    expect(screen.getByText('Dostępne teraz: 0')).toBeInTheDocument()
  })

  it('shows an error state and retries', async () => {
    let fail = true
    server.use(
      http.get('/api/scooters', () =>
        fail
          ? HttpResponse.json(
              { blad: { kod: 'BLAD_SERWERA', komunikat: 'Błąd serwera.', pola: {} } },
              { status: 500 },
            )
          : HttpResponse.json(pageOf(available)),
      ),
      ...catalogHandlers,
    )
    renderApp('/mapa')
    expect(await screen.findByRole('alert')).toBeInTheDocument()

    fail = false
    await userEvent.click(screen.getByRole('button', { name: 'Spróbuj ponownie' }))
    expect(await screen.findByText(`Dostępne teraz: ${available.length}`)).toBeInTheDocument()
    expect(screen.queryByRole('alert')).toBeNull()
  })
})
