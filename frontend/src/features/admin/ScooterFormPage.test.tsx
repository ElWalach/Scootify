import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { AdminScooter, AdminScooterInput } from '../../api/admin/fleet'
import { adminScooterFixture, fleetHandlers, historyFixture } from '../../test/fixtures/admin/fleet'
import { apiError, loggedInAs } from '../../test/fixtures/auth'
import { renderApp } from '../../test/render'
import { server } from '../../test/server'
import { expectNoAxeViolations } from '../../test/a11y'

// The map picker needs a click on the Leaflet map: capture the handler the picker registers.
const picker = vi.hoisted(() => ({
  onClick: undefined as undefined | ((e: { latlng: { lat: number; lng: number } }) => void),
}))
vi.mock('react-leaflet', async () => {
  const mock = await import('../../test/mockReactLeaflet')
  return {
    ...mock,
    useMapEvents: (handlers: { click?: (e: { latlng: { lat: number; lng: number } }) => void }) => {
      picker.onClick = handlers.click
      return null
    },
  }
})

beforeEach(() => {
  server.use(...loggedInAs('administrator'), ...fleetHandlers)
})

/** One scooter whose status and fields follow PUT / PATCH / DELETE, like the real backend. */
function statefulScooter(initial: AdminScooter = adminScooterFixture()) {
  let scooter = initial
  const requests = { put: [] as AdminScooterInput[], patch: [] as unknown[], deleted: 0 }
  server.use(
    http.get('/api/admin/scooters/:id', ({ params }) =>
      Number(params.id) === scooter.id
        ? HttpResponse.json(scooter)
        : apiError(404, 'NIE_ZNALEZIONO', 'Nie znaleziono hulajnogi.'),
    ),
    http.put('/api/admin/scooters/:id', async ({ request }) => {
      const body = (await request.json()) as AdminScooterInput
      requests.put.push(body)
      scooter = { ...scooter, numerSeryjny: body.numerSeryjny }
      return HttpResponse.json(scooter)
    }),
    http.patch('/api/admin/scooters/:id/status', async ({ request }) => {
      const body = (await request.json()) as { status: AdminScooter['status']; notatka?: string }
      requests.patch.push(body)
      scooter = { ...scooter, status: body.status }
      return HttpResponse.json(scooter)
    }),
    http.delete('/api/admin/scooters/:id', () => {
      requests.deleted += 1
      return new HttpResponse(null, { status: 204 })
    }),
  )
  return requests
}

const renderForm = (route: string) => {
  renderApp(route)
  return screen.findByRole('heading', { level: 1 })
}

describe('ScooterFormPage – create (/admin/flota/nowa)', () => {
  it('validates required fields before sending anything', async () => {
    const posts: unknown[] = []
    server.use(
      http.post('/api/admin/scooters', async ({ request }) => {
        posts.push(await request.json())
        return HttpResponse.json({}, { status: 201 })
      }),
    )
    await renderForm('/admin/flota/nowa')
    await userEvent.click(screen.getByRole('button', { name: 'Dodaj hulajnogę' }))
    expect(await screen.findByText('Podaj numer seryjny.')).toBeInTheDocument()
    expect(screen.getByText('Wybierz model.')).toBeInTheDocument()
    expect(screen.getByText('Wybierz strefę.')).toBeInTheDocument()
    expect(posts).toHaveLength(0)

    await expectNoAxeViolations()
  })

  it('posts the form with an automatic code and navigates to the new scooter', async () => {
    const posts: Record<string, unknown>[] = []
    server.use(
      http.post('/api/admin/scooters', async ({ request }) => {
        posts.push((await request.json()) as Record<string, unknown>)
        return HttpResponse.json(adminScooterFixture({ id: 311, kodQr: 'SC-0042' }), {
          status: 201,
        })
      }),
      http.get('/api/admin/scooters/:id', () =>
        HttpResponse.json(adminScooterFixture({ kodQr: 'SC-0042', status: 'dostepna' })),
      ),
    )
    await renderForm('/admin/flota/nowa')
    await userEvent.type(screen.getByLabelText('Numer seryjny'), 'XM-2024-0042')
    await userEvent.selectOptions(screen.getByLabelText('Model'), '1')
    await userEvent.selectOptions(screen.getByLabelText('Strefa'), '1')
    await userEvent.click(screen.getByRole('button', { name: 'Dodaj hulajnogę' }))

    expect(
      await screen.findByRole('heading', { name: 'Edytuj hulajnogę SC-0042' }),
    ).toBeInTheDocument()
    expect(screen.getByText('Dodano hulajnogę SC-0042.')).toBeInTheDocument()
    expect(posts[0]).toMatchObject({
      modelId: 1,
      strefaId: 1,
      numerSeryjny: 'XM-2024-0042',
      bateria: 100,
      status: 'dostepna',
    })
    expect(posts[0]).not.toHaveProperty('kodQr')
  })

  it('maps a 409 conflict onto the code field', async () => {
    server.use(
      http.post('/api/admin/scooters', () =>
        apiError(409, 'KONFLIKT', 'Hulajnoga o tym kodzie już istnieje.', {
          kodQr: 'Ten kod jest już używany.',
        }),
      ),
    )
    await renderForm('/admin/flota/nowa')
    await userEvent.type(screen.getByLabelText('ID pojazdu (kod QR)'), 'SC-0427')
    await userEvent.type(screen.getByLabelText('Numer seryjny'), 'XM-1')
    await userEvent.selectOptions(screen.getByLabelText('Model'), '1')
    await userEvent.selectOptions(screen.getByLabelText('Strefa'), '1')
    await userEvent.click(screen.getByRole('button', { name: 'Dodaj hulajnogę' }))

    expect(await screen.findByText('Ten kod jest już używany.')).toBeInTheDocument()
    expect(screen.getByLabelText('ID pojazdu (kod QR)')).toHaveAttribute('aria-invalid', 'true')
    expect(screen.getByRole('heading', { name: 'Nowa hulajnoga' })).toBeInTheDocument()
  })

  it('offers only the statuses allowed for a new scooter', async () => {
    await renderForm('/admin/flota/nowa')
    expect(screen.getByRole('radio', { name: 'Dostępna' })).toBeEnabled()
    expect(screen.getByRole('radio', { name: 'Do naładowania' })).toBeEnabled()
    expect(screen.getByRole('radio', { name: 'W serwisie' })).toBeEnabled()
    expect(screen.getByRole('radio', { name: 'W użyciu' })).toBeDisabled()
    expect(screen.queryByRole('radio', { name: 'Zarezerwowana' })).not.toBeInTheDocument()
    // Creating does not show the QR panel or the history yet.
    expect(screen.queryByRole('img', { name: /Kod QR/ })).not.toBeInTheDocument()
  })
})

describe('ScooterFormPage – edit (/admin/flota/:id)', () => {
  it('prefills the scooter, shows its QR code and status history', async () => {
    await renderForm('/admin/flota/311')
    expect(screen.getByLabelText('ID pojazdu (kod QR)')).toHaveValue('SC-0311')
    expect(screen.getByLabelText('Numer seryjny')).toHaveValue('SN-2026-88412')
    expect(screen.getByLabelText('Model')).toHaveValue('1')
    expect(screen.getByLabelText('Strefa')).toHaveValue('1')
    expect(screen.getByLabelText('Data zakupu')).toHaveValue('2026-03-14')
    expect(screen.getByText('45%')).toBeInTheDocument()

    expect(await screen.findByRole('img', { name: 'Kod QR SC-0311' })).toBeInTheDocument()
    expect(await screen.findByText('Wymiana hamulca')).toBeInTheDocument()
    expect(screen.getByText('Dostępna → W serwisie')).toBeInTheDocument()
    expect(screen.getByText('Dodano: Dostępna')).toBeInTheDocument()
  })

  it('saves with PUT, sending the stored status unchanged', async () => {
    const requests = statefulScooter()
    await renderForm('/admin/flota/311')
    const serial = screen.getByLabelText('Numer seryjny')
    await userEvent.clear(serial)
    await userEvent.type(serial, 'SN-NEW')
    await userEvent.click(screen.getByRole('button', { name: 'Zapisz zmiany' }))

    expect(await screen.findByText('Zapisano zmiany.')).toBeInTheDocument()
    expect(requests.put[0]).toMatchObject({
      kodQr: 'SC-0311',
      numerSeryjny: 'SN-NEW',
      status: 'w_serwisie',
    })
  })

  it('a code cleared on edit is an error, not a silent "keep current"', async () => {
    const requests = statefulScooter()
    await renderForm('/admin/flota/311')
    await userEvent.clear(screen.getByLabelText('ID pojazdu (kod QR)'))
    await userEvent.click(screen.getByRole('button', { name: 'Zapisz zmiany' }))
    expect(await screen.findByText('Podaj kod hulajnogi.')).toBeInTheDocument()
    expect(requests.put).toHaveLength(0)
  })

  it('lists only the transitions allowed for the current status', async () => {
    statefulScooter()
    await renderForm('/admin/flota/311')
    expect(screen.getByRole('radio', { name: 'W serwisie' })).toBeChecked()
    expect(screen.getByRole('radio', { name: 'Dostępna' })).toBeEnabled()
    expect(screen.getByRole('radio', { name: 'Do naładowania' })).toBeEnabled()
    expect(screen.getByRole('radio', { name: 'W użyciu' })).toBeDisabled()
    expect(screen.queryByRole('button', { name: 'Zmień status' })).not.toBeInTheDocument()
  })

  it('changes status through PATCH with the note, and the form follows', async () => {
    const requests = statefulScooter()
    await renderForm('/admin/flota/311')
    await userEvent.click(screen.getByRole('radio', { name: 'Dostępna' }))
    await userEvent.type(screen.getByLabelText('Notatka (opcjonalnie)'), 'Wymiana klocków')
    await userEvent.click(screen.getByRole('button', { name: 'Zmień status' }))

    expect(await screen.findByText('Status zmieniony.')).toBeInTheDocument()
    expect(requests.patch[0]).toEqual({ status: 'dostepna', notatka: 'Wymiana klocków' })
    await waitFor(() => expect(screen.getByRole('radio', { name: 'Dostępna' })).toBeChecked())
    expect(screen.queryByRole('button', { name: 'Zmień status' })).not.toBeInTheDocument()
  })

  it('shows the server message when a status change is refused', async () => {
    statefulScooter()
    server.use(
      http.patch('/api/admin/scooters/:id/status', () =>
        apiError(409, 'KONFLIKT', 'Hulajnoga ma aktywny przejazd.'),
      ),
    )
    await renderForm('/admin/flota/311')
    await userEvent.click(screen.getByRole('radio', { name: 'Dostępna' }))
    await userEvent.click(screen.getByRole('button', { name: 'Zmień status' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Hulajnoga ma aktywny przejazd.')
  })

  it('a click on the map sets the coordinates', async () => {
    statefulScooter()
    await renderForm('/admin/flota/311')
    await waitFor(() => expect(picker.onClick).toBeDefined())
    picker.onClick?.({ latlng: { lat: 50.0123456789, lng: 19.9876543 } })
    expect(await screen.findByLabelText('Szerokość (lat)')).toHaveValue(50.012346)
    expect(screen.getByLabelText('Długość (lng)')).toHaveValue(19.987654)
  })

  it('deletes the scooter after confirmation and returns to the list', async () => {
    const requests = statefulScooter()
    await renderForm('/admin/flota/311')
    await userEvent.click(screen.getByRole('button', { name: 'Usuń pojazd' }))
    const dialog = await screen.findByRole('dialog')
    await userEvent.click(within(dialog).getByRole('button', { name: 'Usuń' }))
    expect(await screen.findByRole('heading', { name: 'Flota pojazdów' })).toBeInTheDocument()
    expect(requests.deleted).toBe(1)
  })

  it('shows the 409 message in the delete dialog when the scooter has history', async () => {
    const message = 'Hulajnoga ma historię przejazdów – zmień status na W serwisie zamiast usuwać.'
    statefulScooter()
    server.use(http.delete('/api/admin/scooters/:id', () => apiError(409, 'KONFLIKT', message)))
    await renderForm('/admin/flota/311')
    await userEvent.click(screen.getByRole('button', { name: 'Usuń pojazd' }))
    const dialog = await screen.findByRole('dialog')
    await userEvent.click(within(dialog).getByRole('button', { name: 'Usuń' }))
    expect(await within(dialog).findByRole('alert')).toHaveTextContent(message)
    expect(screen.getByRole('heading', { name: 'Edytuj hulajnogę SC-0311' })).toBeInTheDocument()
  })

  it('reports an unknown id as not found', async () => {
    renderApp('/admin/flota/999')
    expect(await screen.findByText('Nie znaleziono hulajnogi')).toBeInTheDocument()
  })

  it('shows the history of a scooter without entries as empty', async () => {
    server.use(
      http.get('/api/admin/scooters/:id/history', () =>
        HttpResponse.json({ elementy: [], strona: 1, liczba: 5, razem: 0 }),
      ),
    )
    expect(historyFixture.length).toBeGreaterThan(0)
    await renderForm('/admin/flota/311')
    expect(await screen.findByText('Brak wpisów.')).toBeInTheDocument()
  })
})
