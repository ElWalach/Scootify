import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { AdminZone } from '../../../api/admin/zones'
import { adminZoneFixture, adminZonesFixture } from '../../../test/fixtures/admin/pricing'
import { apiError } from '../../../test/fixtures/auth'
import { renderWithProviders } from '../../../test/render'
import { server } from '../../../test/server'
import { fireMapClick } from '../../../test/mockReactLeaflet'
import { ZonesTab } from './ZonesTab'

vi.mock('react-leaflet', () => import('../../../test/mockReactLeaflet'))

/** The zones "in the database": writes change it, so the refetch after a save or delete shows the new state. */
let store: AdminZone[]
/** Bodies of the zone write requests, in order. */
let writes: { method: string; url: string; body?: Record<string, unknown> }[]

beforeEach(() => {
  store = structuredClone(adminZonesFixture)
  writes = []
  server.use(
    http.get('/api/admin/zones', () => HttpResponse.json(store)),
    http.post('/api/admin/zones', async ({ request }) => {
      const body = (await request.json()) as Record<string, unknown>
      writes.push({ method: 'POST', url: '/api/admin/zones', body })
      const created = adminZoneFixture({
        ...(body as Partial<AdminZone>),
        id: 99,
        liczbaHulajnog: 0,
      })
      store = [...store, created]
      return HttpResponse.json(created, { status: 201 })
    }),
    http.put('/api/admin/zones/:id', async ({ request, params }) => {
      const id = Number(params.id)
      const body = (await request.json()) as Record<string, unknown>
      writes.push({ method: 'PUT', url: `/api/admin/zones/${id}`, body })
      const updated = { ...adminZoneFixture({ ...(body as Partial<AdminZone>), id }) }
      store = store.map((zone) => (zone.id === id ? { ...zone, ...updated } : zone))
      return HttpResponse.json(updated)
    }),
    http.delete('/api/admin/zones/:id', ({ params }) => {
      const id = Number(params.id)
      writes.push({ method: 'DELETE', url: `/api/admin/zones/${id}` })
      store = store.filter((zone) => zone.id !== id)
      return new HttpResponse(null, { status: 204 })
    }),
  )
})

/** Clicks the map at the given points while the editor is drawing. */
const clickMap = (points: [number, number][]) => {
  for (const [lat, lng] of points) act(() => fireMapClick(lat, lng))
}

const TRIANGLE: [number, number][] = [
  [50.06, 19.93],
  [50.06, 19.94],
  [50.07, 19.935],
]

const renderTab = () => renderWithProviders(<ZonesTab />, { route: '/admin/cennik' })

describe('ZonesTab – list', () => {
  it('lists zones with their type and scooter count, and draws them on the map', async () => {
    renderTab()

    const rynek = within(await screen.findByText('Rynek Główny').then((el) => el.closest('li')!))
    expect(rynek.getByText('Strefa parkowania')).toBeInTheDocument()
    expect(rynek.getByText('12 hulajnóg')).toBeInTheDocument()
    expect(
      within(screen.getByText('Dworzec Główny').closest('li')!).getByText('0 hulajnóg'),
    ).toBeInTheDocument()
    expect(screen.getAllByTestId('zone')).toHaveLength(adminZonesFixture.length)
  })

  it('shows an empty state that starts a new zone', async () => {
    const user = userEvent.setup()
    server.use(http.get('/api/admin/zones', () => HttpResponse.json([])))
    renderTab()

    expect(await screen.findByRole('heading', { name: 'Brak stref' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Dodaj pierwszą strefę' }))
    expect(
      await screen.findByRole('heading', { level: 2, name: 'Nowa strefa' }),
    ).toBeInTheDocument()
  })

  it('shows an error state with a retry', async () => {
    const user = userEvent.setup()
    server.use(
      http.get('/api/admin/zones', () =>
        apiError(500, 'BLAD_SERWERA', 'Coś poszło nie tak. Spróbuj ponownie.'),
      ),
    )
    renderTab()
    expect(await screen.findByRole('alert')).toHaveTextContent('Nie udało się pobrać stref.')

    server.use(http.get('/api/admin/zones', () => HttpResponse.json(store)))
    await user.click(screen.getByRole('button', { name: 'Spróbuj ponownie' }))
    expect(await screen.findByText('Rynek Główny')).toBeInTheDocument()
  })
})

describe('ZonesTab – drawing', () => {
  it('adds a vertex for every map click while drawing', async () => {
    const user = userEvent.setup()
    renderTab()
    await screen.findByText('Rynek Główny')
    await user.click(screen.getByRole('button', { name: 'Dodaj strefę' }))

    expect(screen.getByText('Kliknij mapę, aby dodać pierwszy punkt strefy.')).toBeInTheDocument()
    clickMap([TRIANGLE[0]])
    expect(screen.getByText(/Punktów: 1\./)).toBeInTheDocument()

    clickMap(TRIANGLE.slice(1))
    expect(screen.getByText(/Punktów: 3\./)).toBeInTheDocument()
    // three stored zones plus the draft polygon
    expect(screen.getAllByTestId('zone')).toHaveLength(adminZonesFixture.length + 1)
    expect(screen.getByRole('button', { name: 'Cofnij punkt' })).toBeEnabled()
  })

  it('stops adding vertices after “Zakończ rysowanie” and resumes on request', async () => {
    const user = userEvent.setup()
    renderTab()
    await screen.findByText('Rynek Główny')
    await user.click(screen.getByRole('button', { name: 'Dodaj strefę' }))
    clickMap(TRIANGLE)

    await user.click(screen.getByRole('button', { name: 'Zakończ rysowanie' }))
    expect(screen.getByText('Kształt gotowy: 3 punktów.')).toBeInTheDocument()
    clickMap([[50.08, 19.9]])
    expect(screen.getByText('Kształt gotowy: 3 punktów.')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Wznów rysowanie' }))
    clickMap([[50.08, 19.9]])
    expect(screen.getByText(/Punktów: 4\./)).toBeInTheDocument()
  })

  it('undoes the last vertex and clears the whole shape', async () => {
    const user = userEvent.setup()
    renderTab()
    await screen.findByText('Rynek Główny')
    await user.click(screen.getByRole('button', { name: 'Dodaj strefę' }))
    clickMap(TRIANGLE)

    await user.click(screen.getByRole('button', { name: 'Cofnij punkt' }))
    expect(screen.getByText(/Punktów: 2\./)).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Wyczyść' }))
    expect(screen.getByText('Kliknij mapę, aby dodać pierwszy punkt strefy.')).toBeInTheDocument()
  })

  it('keeps saving disabled until the shape has an area', async () => {
    const user = userEvent.setup()
    renderTab()
    await screen.findByText('Rynek Główny')
    await user.click(screen.getByRole('button', { name: 'Dodaj strefę' }))
    await user.type(screen.getByLabelText('Nazwa strefy'), 'Plac')
    clickMap([
      [50.06, 19.93],
      [50.065, 19.935],
      [50.07, 19.94],
    ])
    await user.click(screen.getByRole('button', { name: 'Zakończ rysowanie' }))

    expect(screen.getByRole('button', { name: 'Zapisz strefę' })).toBeDisabled()
    expect(screen.getByText('Punkty nie mogą leżeć na jednej linii.')).toBeInTheDocument()
  })

  it('creates a zone from the drawn points and the form', async () => {
    const user = userEvent.setup()
    renderTab()
    await screen.findByText('Rynek Główny')
    await user.click(screen.getByRole('button', { name: 'Dodaj strefę' }))
    await user.type(screen.getByLabelText('Nazwa strefy'), 'Plac Nowy')
    await user.selectOptions(screen.getByLabelText('Typ strefy'), 'obszar')
    clickMap([[50.0612345, 19.93], ...TRIANGLE.slice(1)])
    await user.click(screen.getByRole('button', { name: 'Zakończ rysowanie' }))
    await user.click(screen.getByRole('button', { name: 'Zapisz strefę' }))

    await waitFor(() => expect(screen.queryByRole('heading', { name: 'Nowa strefa' })).toBeNull())
    expect(writes).toEqual([
      {
        method: 'POST',
        url: '/api/admin/zones',
        body: {
          nazwa: 'Plac Nowy',
          typ: 'obszar',
          wielokat: [
            [50.061235, 19.93],
            [50.06, 19.94],
            [50.07, 19.935],
          ],
        },
      },
    ])
    expect(await screen.findByText('Plac Nowy')).toBeInTheDocument()
  })

  it('edits an existing zone: starts from its ring and sends it back without the closing point', async () => {
    const user = userEvent.setup()
    const closed: AdminZone = adminZoneFixture({
      wielokat: [...adminZoneFixture().wielokat, adminZoneFixture().wielokat[0]],
    })
    store = [closed]
    renderTab()
    await user.click(await screen.findByRole('button', { name: 'Edytuj strefę Rynek Główny' }))

    expect(screen.getByRole('heading', { level: 2, name: 'Edycja strefy' })).toBeInTheDocument()
    expect(screen.getByText(/Punktów: 4\./)).toBeInTheDocument()
    expect(screen.getByLabelText('Nazwa strefy')).toHaveValue('Rynek Główny')

    await user.clear(screen.getByLabelText('Nazwa strefy'))
    await user.type(screen.getByLabelText('Nazwa strefy'), 'Rynek')
    await user.click(screen.getByRole('button', { name: 'Zakończ rysowanie' }))
    await user.click(screen.getByRole('button', { name: 'Zapisz strefę' }))

    await waitFor(() => expect(writes).toHaveLength(1))
    expect(writes[0]).toMatchObject({ method: 'PUT', url: '/api/admin/zones/1' })
    expect(writes[0].body?.wielokat).toHaveLength(4)
    expect(writes[0].body?.nazwa).toBe('Rynek')
  })

  it('shows a taken name on the name field', async () => {
    const user = userEvent.setup()
    server.use(
      http.post('/api/admin/zones', () =>
        apiError(409, 'KONFLIKT', 'Strefa o takiej nazwie już istnieje.', {
          nazwa: 'Strefa o takiej nazwie już istnieje.',
        }),
      ),
    )
    renderTab()
    await screen.findByText('Rynek Główny')
    await user.click(screen.getByRole('button', { name: 'Dodaj strefę' }))
    await user.type(screen.getByLabelText('Nazwa strefy'), 'Rynek Główny')
    clickMap(TRIANGLE)
    await user.click(screen.getByRole('button', { name: 'Zakończ rysowanie' }))
    await user.click(screen.getByRole('button', { name: 'Zapisz strefę' }))

    expect(await screen.findByText('Strefa o takiej nazwie już istnieje.')).toBeInTheDocument()
    expect(screen.getByLabelText('Nazwa strefy')).toHaveAttribute('aria-invalid', 'true')
  })

  it('asks for a name before saving a finished shape', async () => {
    const user = userEvent.setup()
    renderTab()
    await screen.findByText('Rynek Główny')
    await user.click(screen.getByRole('button', { name: 'Dodaj strefę' }))
    clickMap(TRIANGLE)
    await user.click(screen.getByRole('button', { name: 'Zakończ rysowanie' }))
    await user.click(screen.getByRole('button', { name: 'Zapisz strefę' }))

    expect(await screen.findByText('Podaj nazwę strefy.')).toBeInTheDocument()
    expect(writes).toHaveLength(0)
  })
})

describe('ZonesTab – delete', () => {
  it('asks for confirmation and removes the zone', async () => {
    const user = userEvent.setup()
    renderTab()
    await user.click(await screen.findByRole('button', { name: 'Usuń strefę Dworzec Główny' }))

    const dialog = await screen.findByRole('dialog', { name: 'Usunąć strefę?' })
    await user.click(within(dialog).getByRole('button', { name: 'Usuń strefę' }))

    await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Usunąć strefę?' })).toBeNull())
    expect(writes).toEqual([{ method: 'DELETE', url: '/api/admin/zones/7' }])
    expect(screen.queryByText('Dworzec Główny')).toBeNull()
  })

  it('shows the 409 message when scooters are still assigned and keeps the zone', async () => {
    const user = userEvent.setup()
    server.use(
      http.delete('/api/admin/zones/:id', () =>
        apiError(
          409,
          'KONFLIKT',
          'Do strefy są przypisane hulajnogi – przenieś je do innej strefy.',
        ),
      ),
    )
    renderTab()
    await user.click(await screen.findByRole('button', { name: 'Usuń strefę Rynek Główny' }))
    const dialog = await screen.findByRole('dialog', { name: 'Usunąć strefę?' })
    await user.click(within(dialog).getByRole('button', { name: 'Usuń strefę' }))

    expect(
      await within(dialog).findByText(
        'Do strefy są przypisane hulajnogi – przenieś je do innej strefy.',
      ),
    ).toBeInTheDocument()
    expect(screen.getByText('Rynek Główny')).toBeInTheDocument()
  })

  it('leaves the editor when the zone being edited is deleted', async () => {
    const user = userEvent.setup()
    renderTab()
    await user.click(await screen.findByRole('button', { name: 'Edytuj strefę Dworzec Główny' }))
    expect(screen.getByRole('heading', { name: 'Edycja strefy' })).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Usuń strefę Dworzec Główny' }))
    await user.click(
      within(await screen.findByRole('dialog')).getByRole('button', { name: 'Usuń strefę' }),
    )

    await waitFor(() => expect(screen.queryByRole('heading', { name: 'Edycja strefy' })).toBeNull())
  })
})
