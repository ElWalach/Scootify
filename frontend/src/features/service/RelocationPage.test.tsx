import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { apiError } from '../../test/fixtures/auth'
import { stubViewport } from '../../test/viewport'
import { relocationHandlers, relocationViewFixture } from '../../test/fixtures/service/relocation'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import { fireMapClick } from '../../test/mockReactLeaflet'
import { uploadFile } from '../../test/files'
import RelocationPage from './RelocationPage'
import { expectNoAxeViolations } from '../../test/a11y'

vi.mock('react-leaflet', () => import('../../test/mockReactLeaflet'))

const ROUTE = '/serwis/relokacja/14'
const PATH = '/serwis/relokacja/:id'
/** Centre of the zone "Rynek Główny" in the fixture; a tap here is inside the polygon. */
const INSIDE = { lat: 50.0615, lng: 19.937 }
/** Well outside the zone polygon. */
const OUTSIDE = { lat: 50.04, lng: 19.9 }

beforeEach(() => {
  URL.createObjectURL = vi.fn(() => 'blob:control-photo')
  URL.revokeObjectURL = vi.fn()
  server.use(...relocationHandlers())
})

afterEach(() => {
  delete (navigator as { geolocation?: unknown }).geolocation
})

/** Browser GPS: `point` is returned, `null` simulates a denied / unavailable position. */
function stubGeolocation(point: { lat: number; lng: number } | null) {
  Object.defineProperty(navigator, 'geolocation', {
    configurable: true,
    value: {
      getCurrentPosition: (ok: PositionCallback, fail?: PositionErrorCallback) => {
        if (point)
          ok({ coords: { latitude: point.lat, longitude: point.lng } } as GeolocationPosition)
        else fail?.({} as GeolocationPositionError)
      },
      watchPosition: vi.fn(),
      clearWatch: vi.fn(),
    },
  })
}

const renderPage = (route = ROUTE) => renderWithProviders(<RelocationPage />, { route, path: PATH })

/** The row of one vehicle in the list ("SC-0761 · W vanie …"). */
const vehicleRow = async (kodQr: string) => {
  const list = await screen.findByRole('list', { name: 'Pojazdy relokacji' })
  const row = within(list)
    .getAllByRole('listitem')
    .find((item) => within(item).queryByText(kodQr))
  if (!row) throw new Error(`no row for ${kodQr}`)
  return row
}

/** Opens the deliver dialog for a vehicle that is in the van and fills photo + checklist. */
async function fillDelivery(user: ReturnType<typeof userEvent.setup>, kodQr: string) {
  await user.click(await screen.findByRole('button', { name: `Dostarcz ${kodQr}` }))
  const dialog = await screen.findByRole('dialog', { name: `Dostarczenie: ${kodQr}` })
  await user.upload(
    within(dialog).getByLabelText('Plik zdjęcia kontrolnego'),
    uploadFile('kontrolne.jpg', 'image/jpeg'),
  )
  for (const label of [
    'Nie blokuje chodnika ani przejścia',
    'Hulajnoga stoi pionowo',
    'GPS: pojazd w strefie docelowej',
  ]) {
    await user.click(within(dialog).getByRole('checkbox', { name: label }))
  }
  return dialog
}

describe('RelocationPage – screen', () => {
  it('shows the target zone, the progress and each vehicle with its status', async () => {
    renderPage()

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Relokacja → Rynek Główny' }),
    ).toBeInTheDocument()
    expect(screen.getByText('1 / 3')).toBeInTheDocument()
    expect(screen.getByTestId('zone')).toHaveAttribute('data-color', 'var(--color-accent)')

    expect(within(await vehicleRow('SC-0555')).getByText('Dostarczona')).toBeInTheDocument()
    expect(within(await vehicleRow('SC-0761')).getByText('W vanie')).toBeInTheDocument()
    expect(within(await vehicleRow('SC-0640')).getByText(/^Do pobrania · /)).toBeInTheDocument()

    await expectNoAxeViolations()
  })

  it('draws the route line from the serwisant to the next stop', async () => {
    renderPage()
    await screen.findByRole('heading', { level: 1 })

    // A vehicle is in the van, so the route leads to the zone.
    expect(screen.getByTestId('polyline')).toHaveAttribute('data-points', '2')
  })

  it('shows a not-found message for an unknown relocation', async () => {
    server.use(
      http.get('/api/service/relocations/:taskId', () =>
        apiError(404, 'NIE_ZNALEZIONO', 'Nie znaleziono relokacji.'),
      ),
    )
    renderPage()

    expect(await screen.findByText('Nie znaleziono tej relokacji.')).toBeInTheDocument()
  })

  it('shows an error for a non-numeric id without calling the API', async () => {
    renderPage('/serwis/relokacja/abc')

    expect(await screen.findByText('Nie ma takiego zadania')).toBeInTheDocument()
  })
})

describe('RelocationPage – pickup', () => {
  it('moves a vehicle into the van and updates its status', async () => {
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Odbierz SC-0640' }))

    await waitFor(async () =>
      expect(within(await vehicleRow('SC-0640')).getByText('W vanie')).toBeInTheDocument(),
    )
    expect(screen.getByText('1 / 3')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Dostarcz SC-0640' })).toBeInTheDocument()
  })

  it('shows the API message when the vehicle cannot be picked up', async () => {
    server.use(
      http.post('/api/service/relocations/:taskId/vehicles/:scooterId/pickup', () =>
        apiError(409, 'KONFLIKT', 'Zadanie nie zostało rozpoczęte.'),
      ),
    )
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Odbierz SC-0640' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Zadanie nie zostało rozpoczęte.')
    expect(within(await vehicleRow('SC-0640')).getByText(/^Do pobrania · /)).toBeInTheDocument()
  })
})

describe('RelocationPage – deliver dialog', () => {
  it('opens from the "Potwierdź zaparkowanie" button for the vehicle in the van', async () => {
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Potwierdź zaparkowanie' }))

    expect(await screen.findByRole('dialog', { name: 'Dostarczenie: SC-0761' })).toBeInTheDocument()
  })

  it('requires a control photo', async () => {
    stubGeolocation(INSIDE)
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Dostarcz SC-0761' }))
    const dialog = await screen.findByRole('dialog')
    await user.click(within(dialog).getByRole('checkbox', { name: 'Hulajnoga stoi pionowo' }))
    await user.click(within(dialog).getByRole('button', { name: 'Potwierdź zaparkowanie' }))

    expect(await within(dialog).findByRole('alert')).toHaveTextContent(
      'Zrób zdjęcie kontrolne, zanim potwierdzisz.',
    )
  })

  it('requires every checklist item', async () => {
    stubGeolocation(INSIDE)
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Dostarcz SC-0761' }))
    const dialog = await screen.findByRole('dialog')
    await user.upload(
      within(dialog).getByLabelText('Plik zdjęcia kontrolnego'),
      uploadFile('kontrolne.jpg', 'image/jpeg'),
    )
    await user.click(
      within(dialog).getByRole('checkbox', { name: 'Nie blokuje chodnika ani przejścia' }),
    )
    await user.click(within(dialog).getByRole('button', { name: 'Potwierdź zaparkowanie' }))

    expect(await within(dialog).findByRole('alert')).toHaveTextContent(
      'Zaznacz wszystkie punkty listy kontrolnej.',
    )
  })

  it('rejects a photo that is not a JPEG or PNG and does not accept it', async () => {
    stubGeolocation(INSIDE)
    // user-event filters by `accept` by default; turn that off to exercise the component's own type check.
    const user = userEvent.setup({ applyAccept: false })
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Dostarcz SC-0761' }))
    const dialog = await screen.findByRole('dialog')
    const input = within(dialog).getByLabelText('Plik zdjęcia kontrolnego')
    await user.upload(input, uploadFile('plik.gif', 'image/gif'))

    expect(await within(dialog).findByRole('alert')).toHaveTextContent('JPG lub PNG')
    expect(within(dialog).queryByAltText('Podgląd zdjęcia kontrolnego')).not.toBeInTheDocument()
  })

  it('delivers the vehicle: the status changes and the dialog closes', async () => {
    stubGeolocation(INSIDE)
    const user = userEvent.setup()
    renderPage()
    const dialog = await fillDelivery(user, 'SC-0761')
    await user.click(within(dialog).getByRole('button', { name: 'Potwierdź zaparkowanie' }))

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    expect(within(await vehicleRow('SC-0761')).getByText('Dostarczona')).toBeInTheDocument()
    expect(screen.getByText('2 / 3')).toBeInTheDocument()
  })

  it('keeps the dialog open and shows the distance when the point is outside the zone', async () => {
    stubGeolocation(OUTSIDE)
    const user = userEvent.setup()
    renderPage()
    const dialog = await fillDelivery(user, 'SC-0761')
    await user.click(within(dialog).getByRole('button', { name: 'Potwierdź zaparkowanie' }))

    const alert = await within(dialog).findByRole('alert')
    expect(alert).toHaveTextContent('Hulajnoga jest poza strefą docelową „Rynek Główny”')
    expect(alert).toHaveTextContent(/\d+ m od jej środka/)
    expect(screen.getByRole('dialog')).toBeInTheDocument()
    expect(within(await vehicleRow('SC-0761')).getByText('W vanie')).toBeInTheDocument()
  })

  it('uses the tapped map point when GPS is unavailable', async () => {
    stubGeolocation(null)
    const user = userEvent.setup()
    renderPage()
    await screen.findByRole('heading', { level: 1 })

    act(() => fireMapClick(OUTSIDE.lat, OUTSIDE.lng)) // outside the zone: ignored
    act(() => fireMapClick(INSIDE.lat, INSIDE.lng))

    await user.click(await screen.findByRole('button', { name: 'Dostarcz SC-0761' }))
    const dialog = await screen.findByRole('dialog')
    expect(within(dialog).getByText('Brak pozycji GPS.')).toBeInTheDocument()

    await user.click(within(dialog).getByRole('button', { name: 'Użyj pozycji z mapy' }))
    expect(within(dialog).getByText(/pozycja z mapy/)).toBeInTheDocument()
  })

  it('disables "Użyj pozycji z mapy" until a point inside the zone is tapped', async () => {
    stubGeolocation(null)
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Dostarcz SC-0761' }))
    const dialog = await screen.findByRole('dialog')

    expect(within(dialog).getByRole('button', { name: 'Użyj pozycji z mapy' })).toBeDisabled()
  })

  it('completes the relocation when the last vehicle is delivered', async () => {
    server.use(...relocationHandlers(lastVehicleInVan()))
    stubGeolocation(INSIDE)
    const user = userEvent.setup()
    renderPage()
    const dialog = await fillDelivery(user, 'SC-0761')
    await user.click(within(dialog).getByRole('button', { name: 'Potwierdź zaparkowanie' }))

    expect(await screen.findByRole('heading', { name: 'Relokacja zakończona' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Wróć do zadań' })).toHaveAttribute(
      'href',
      '/serwis/zadania',
    )
    expect(screen.queryByRole('button', { name: 'Potwierdź zaparkowanie' })).not.toBeInTheDocument()
  })
})

describe('RelocationPage – desktop (lg)', () => {
  beforeEach(() => stubViewport(true))
  afterEach(() => vi.unstubAllGlobals())

  it('keeps the vehicle list and the confirmation on the right of the map', async () => {
    renderPage()

    const list = await screen.findByRole('list', { name: 'Pojazdy relokacji' })
    expect(within(list).getAllByRole('listitem').length).toBeGreaterThan(0)
    expect(screen.getByRole('button', { name: 'Potwierdź zaparkowanie' })).toBeInTheDocument()
  })

  it('has no axe violations', async () => {
    renderPage()

    await screen.findByRole('list', { name: 'Pojazdy relokacji' })
    await expectNoAxeViolations()
  })
})

/** Two vehicles already delivered, the last one in the van. */
function lastVehicleInVan() {
  const view = relocationViewFixture()
  view.pojazdy[2].status = 'dostarczona'
  view.pojazdy[2].hulajnoga.status = 'dostepna'
  return view
}
