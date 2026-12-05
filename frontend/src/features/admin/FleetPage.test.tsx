import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { beforeEach, describe, expect, it } from 'vitest'
import { adminScootersFixture, fleetHandlers } from '../../test/fixtures/admin/fleet'
import { apiError, loggedInAs } from '../../test/fixtures/auth'
import { pageOf } from '../../test/fixtures/catalog'
import { renderApp } from '../../test/render'
import { server } from '../../test/server'
import { expectNoAxeViolations } from '../../test/a11y'

beforeEach(() => {
  server.use(...loggedInAs('administrator'), ...fleetHandlers)
})

/** Query strings of the list requests (`liczba=20`); the tab counts use `liczba=1` and are ignored. */
function recordListRequests(razem?: number) {
  const requests: URLSearchParams[] = []
  server.use(
    http.get('/api/admin/scooters', ({ request }) => {
      const params = new URL(request.url).searchParams
      if (params.get('liczba') !== '20') return HttpResponse.json(pageOf(adminScootersFixture))
      requests.push(params)
      const page = pageOf(adminScootersFixture)
      return HttpResponse.json({
        ...page,
        strona: Number(params.get('strona') ?? 1),
        razem: razem ?? page.razem,
      })
    }),
  )
  return { last: () => requests.at(-1) ?? new URLSearchParams() }
}

const renderFleet = (route = '/admin/flota') => {
  renderApp(route)
  return screen.findByRole('table')
}

describe('FleetPage', () => {
  it('lists scooters with model, status, battery, zone and last ride', async () => {
    const table = await renderFleet()
    const row = within(table).getByRole('row', { name: /SC-0427/ })
    expect(within(row).getByText('Segway Ninebot Max G30')).toBeInTheDocument()
    expect(within(row).getByText('Dostępna')).toBeInTheDocument()
    expect(within(row).getByText('82%')).toBeInTheDocument()
    expect(within(row).getByText('Kazimierz')).toBeInTheDocument()
    expect(within(row).getByText('—')).toBeInTheDocument()
    expect(screen.getByText('3 hulajnogi w systemie')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Wszystkie (3)' })).toHaveAttribute(
      'aria-pressed',
      'true',
    )

    await expectNoAxeViolations()
  })

  it('reads the filters from the URL (shareable links)', async () => {
    const requests = recordListRequests()
    await renderFleet('/admin/flota?status=w_serwisie&q=SC-03&sort=-bateria')
    await waitFor(() => expect(requests.last().get('status')).toBe('w_serwisie'))
    expect(requests.last().get('q')).toBe('SC-03')
    expect(requests.last().get('sort')).toBe('-bateria')
    expect(requests.last().get('strona')).toBe('1')
    expect(screen.getByRole('button', { name: /W serwisie/ })).toHaveAttribute(
      'aria-pressed',
      'true',
    )
    expect(screen.getByRole('searchbox')).toHaveValue('SC-03')
  })

  it('status tabs filter the list and are reflected in the URL request', async () => {
    const requests = recordListRequests()
    await renderFleet()
    await userEvent.click(screen.getByRole('button', { name: /Do naładowania/ }))
    await waitFor(() => expect(requests.last().get('status')).toBe('do_naladowania'))
    expect(screen.getByRole('button', { name: /Do naładowania/ })).toHaveAttribute(
      'aria-pressed',
      'true',
    )
    expect(screen.getByRole('button', { name: /Wszystkie/ })).toHaveAttribute(
      'aria-pressed',
      'false',
    )
  })

  it('search is debounced into the q parameter', async () => {
    const requests = recordListRequests()
    await renderFleet()
    await userEvent.type(screen.getByRole('searchbox', { name: /Szukaj po kodzie/ }), 'XM-20')
    await waitFor(() => expect(requests.last().get('q')).toBe('XM-20'))
    expect(requests.last().get('q')).toBe('XM-20')
  })

  it('model filter lives behind the Filtry toggle and is sent to the API', async () => {
    const requests = recordListRequests()
    await renderFleet()
    expect(screen.queryByLabelText('Model')).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Filtry' }))
    await userEvent.selectOptions(screen.getByLabelText('Model'), '2')
    await waitFor(() => expect(requests.last().get('model')).toBe('2'))
    expect(screen.getByLabelText('Strefa')).toHaveValue('')
  })

  it('sorts by battery: first descending, then ascending', async () => {
    const requests = recordListRequests()
    await renderFleet()
    const battery = screen.getByRole('columnheader', { name: /Bateria/ })
    await userEvent.click(within(battery).getByRole('button'))
    await waitFor(() => expect(requests.last().get('sort')).toBe('-bateria'))
    expect(battery).toHaveAttribute('aria-sort', 'descending')
    await userEvent.click(within(battery).getByRole('button'))
    await waitFor(() => expect(requests.last().get('sort')).toBe('bateria'))
    expect(battery).toHaveAttribute('aria-sort', 'ascending')
  })

  it('shows an empty state with a reset for filters that match nothing', async () => {
    server.use(
      http.get('/api/admin/scooters', ({ request }) => {
        const params = new URL(request.url).searchParams
        return HttpResponse.json(pageOf(params.get('q') ? [] : adminScootersFixture))
      }),
    )
    renderApp('/admin/flota?q=nic')
    expect(await screen.findByText('Brak hulajnóg')).toBeInTheDocument()
    // The toolbar has its own reset; the empty state's button is the last one in the DOM.
    const resets = screen.getAllByRole('button', { name: 'Wyczyść filtry' })
    await userEvent.click(resets[resets.length - 1])
    expect(await screen.findByRole('table')).toBeInTheDocument()
    expect(screen.getByRole('searchbox')).toHaveValue('')
  })

  it('shows an error state with retry', async () => {
    let failing = true
    server.use(
      http.get('/api/admin/scooters', ({ request }) => {
        if (new URL(request.url).searchParams.get('liczba') !== '20') {
          return HttpResponse.json(pageOf(adminScootersFixture))
        }
        return failing
          ? apiError(500, 'BLAD_SERWERA', 'Błąd')
          : HttpResponse.json(pageOf(adminScootersFixture))
      }),
    )
    renderApp('/admin/flota')
    expect(await screen.findByText('Coś poszło nie tak')).toBeInTheDocument()
    failing = false
    await userEvent.click(screen.getByRole('button', { name: 'Spróbuj ponownie' }))
    expect(await screen.findByRole('table')).toBeInTheDocument()
  })

  it('paginates with the page number in the URL', async () => {
    const requests = recordListRequests(45)
    await renderFleet()
    expect(screen.getByText('Pokazano 1–20 z 45 pojazdów')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Strona 2' }))
    await waitFor(() => expect(requests.last().get('strona')).toBe('2'))
  })

  it('links to the create form and to each scooter', async () => {
    await renderFleet()
    expect(screen.getByRole('link', { name: /Dodaj hulajnogę/ })).toHaveAttribute(
      'href',
      '/admin/flota/nowa',
    )
    expect(screen.getByRole('link', { name: 'SC-0427' })).toHaveAttribute(
      'href',
      '/admin/flota/427',
    )
    expect(screen.getByRole('link', { name: 'Edytuj SC-0311' })).toHaveAttribute(
      'href',
      '/admin/flota/311',
    )
  })

  it('deletes a scooter after confirmation and refreshes the list', async () => {
    let deletedId: string | undefined
    server.use(
      http.delete('/api/admin/scooters/:id', ({ params }) => {
        deletedId = String(params.id)
        return new HttpResponse(null, { status: 204 })
      }),
    )
    await renderFleet()
    await userEvent.click(screen.getByRole('button', { name: 'Usuń SC-0427' }))
    const dialog = await screen.findByRole('dialog')
    expect(
      within(dialog).getByRole('heading', { name: 'Usunąć hulajnogę SC-0427?' }),
    ).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: 'Anuluj' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(deletedId).toBeUndefined()

    await userEvent.click(screen.getByRole('button', { name: 'Usuń SC-0427' }))
    await userEvent.click(
      within(await screen.findByRole('dialog')).getByRole('button', { name: 'Usuń' }),
    )
    expect(await screen.findByRole('status')).toHaveTextContent('Usunięto hulajnogę SC-0427.')
    expect(deletedId).toBe('427')
  })

  it('keeps the dialog open and shows the 409 message when the scooter has history', async () => {
    const message = 'Hulajnoga ma historię przejazdów – zmień status na W serwisie zamiast usuwać.'
    server.use(http.delete('/api/admin/scooters/:id', () => apiError(409, 'KONFLIKT', message)))
    await renderFleet()
    await userEvent.click(screen.getByRole('button', { name: 'Usuń SC-0427' }))
    const dialog = await screen.findByRole('dialog')
    await userEvent.click(within(dialog).getByRole('button', { name: 'Usuń' }))
    expect(await within(dialog).findByRole('alert')).toHaveTextContent(message)
    expect(screen.getByRole('dialog')).toBeInTheDocument()
    expect(screen.queryByRole('status')).not.toBeInTheDocument()
  })
})
