import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { stubViewport } from '../../test/viewport'
import { apiError } from '../../test/fixtures/auth'
import {
  scooterDetailFixture,
  scooterReportFixture,
  serviceScooterHandlers,
} from '../../test/fixtures/service/scooters'
import { serviceTaskHandlers } from '../../test/fixtures/service/tasks'
import { emitDecode, qrMock, resetQrMock } from '../../test/mockHtml5Qrcode'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import ScannerPage from './ScannerPage'
import { expectNoAxeViolations } from '../../test/a11y'

vi.mock('html5-qrcode', () => import('../../test/mockHtml5Qrcode'))

beforeEach(() => {
  resetQrMock()
  server.use(...serviceScooterHandlers, ...serviceTaskHandlers)
})

const renderPage = (route = '/serwis/skanuj') => renderWithProviders(<ScannerPage />, { route })

/** Types a code into the manual entry and submits it ("Wpisz ID ręcznie" → "Szukaj"). */
async function lookUpByHand(code: string) {
  await userEvent.click(screen.getByRole('button', { name: 'Wpisz ID ręcznie' }))
  await userEvent.type(screen.getByLabelText('ID hulajnogi (kod QR)'), code)
  await userEvent.click(screen.getByRole('button', { name: 'Szukaj' }))
}

const foundHeading = (code: string) => screen.findByRole('heading', { name: `Wykryto: ${code}` })

describe('ScannerPage – lookup', () => {
  it('shows the vehicle card for a code typed by hand', async () => {
    renderPage()

    await lookUpByHand('SC-0203')

    expect(await foundHeading('SC-0203')).toBeInTheDocument()
    expect(screen.getByText('Scootify S3 · bateria 4% · Bronowice')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Wymień baterię' })).toBeEnabled()
    expect(screen.getByRole('button', { name: 'Pobierz do vana' })).toBeEnabled()

    await expectNoAxeViolations()
  })

  it('shows the vehicle card for a scanned code and releases the camera', async () => {
    renderPage()
    await waitFor(() => expect(qrMock.start).toHaveBeenCalled())

    emitDecode('SC-0203')

    expect(await foundHeading('SC-0203')).toBeInTheDocument()
    await waitFor(() => expect(qrMock.stop).toHaveBeenCalled())
  })

  it('says so when no scooter has the code, and lets the serwisant scan again', async () => {
    renderPage()
    await lookUpByHand('SC-9999')

    expect(await screen.findByRole('heading', { name: 'Nie znaleziono hulajnogi' })).toBeVisible()
    expect(
      screen.getByText('Nie ma hulajnogi o kodzie „SC-9999”. Sprawdź kod i spróbuj ponownie.'),
    ).toBeVisible()

    await userEvent.click(screen.getByRole('button', { name: 'Skanuj ponownie' }))

    await waitFor(() => expect(qrMock.start).toHaveBeenCalledTimes(2))
    expect(
      screen.queryByRole('heading', { name: 'Nie znaleziono hulajnogi' }),
    ).not.toBeInTheDocument()
  })

  it('asks for a code before searching an empty manual entry', async () => {
    renderPage()
    await userEvent.click(screen.getByRole('button', { name: 'Wpisz ID ręcznie' }))
    await userEvent.click(screen.getByRole('button', { name: 'Szukaj' }))

    expect(await screen.findByText('Wpisz kod hulajnogi, np. SC-0203.')).toBeInTheDocument()
    expect(qrMock.start).toHaveBeenCalledTimes(1)
  })

  it('offers diagnostics of an open fault report', async () => {
    server.use(
      http.get('/api/service/scooters/by-code/:kodQr', () =>
        HttpResponse.json(scooterDetailFixture({ zgloszenia: [scooterReportFixture()] })),
      ),
    )
    renderPage()
    await lookUpByHand('SC-0203')

    const list = await screen.findByRole('list', { name: 'Zgłoszenia' })
    expect(within(list).getByText('Uszkodzony hamulec')).toBeInTheDocument()
    expect(within(list).getByRole('link', { name: 'Diagnostyka' })).toHaveAttribute(
      'href',
      '/serwis/naprawy/7',
    )
  })

  it('names the task the visit is for when opened from the task list', async () => {
    renderPage('/serwis/skanuj?zadanie=12')

    expect(await screen.findByText('Zadanie: Bateria 4% — wymiana · SC-0203')).toBeInTheDocument()
  })
})

describe('ScannerPage – actions', () => {
  it('replaces the battery after confirmation and reports the success', async () => {
    // Stateful like the backend: the refetch after the swap must keep the new level.
    let battery = 4
    server.use(
      http.get('/api/service/scooters/by-code/:kodQr', () =>
        HttpResponse.json(scooterDetailFixture({ bateria: battery })),
      ),
      http.post('/api/service/scooters/:id/battery-swap', () => {
        battery = 100
        return HttpResponse.json(
          scooterDetailFixture({ bateria: 100, status: 'dostepna', zadania: [] }),
        )
      }),
    )
    renderPage()
    await lookUpByHand('SC-0203')
    await userEvent.click(await screen.findByRole('button', { name: 'Wymień baterię' }))

    const dialog = await screen.findByRole('dialog', { name: 'Wymienić baterię?' })
    await userEvent.click(within(dialog).getByRole('button', { name: 'Potwierdź' }))

    expect(
      await screen.findByText('Bateria wymieniona na 100%. Zadanie baterii zamknięte.'),
    ).toBeInTheDocument()
    expect(await screen.findByText('Scootify S3 · bateria 100% · Bronowice')).toBeInTheDocument()
    expect(screen.queryByRole('dialog', { name: 'Wymienić baterię?' })).not.toBeInTheDocument()
  })

  it('can cancel the battery swap without calling the API', async () => {
    const swap = vi.fn()
    server.use(
      http.post('/api/service/scooters/:id/battery-swap', () => {
        swap()
        return HttpResponse.json(scooterDetailFixture({ bateria: 100 }))
      }),
    )
    renderPage()
    await lookUpByHand('SC-0203')
    await userEvent.click(await screen.findByRole('button', { name: 'Wymień baterię' }))

    const dialog = await screen.findByRole('dialog', { name: 'Wymienić baterię?' })
    await userEvent.click(within(dialog).getByRole('button', { name: 'Anuluj' }))

    await waitFor(() =>
      expect(screen.queryByRole('dialog', { name: 'Wymienić baterię?' })).not.toBeInTheDocument(),
    )
    expect(swap).not.toHaveBeenCalled()
  })

  it('sends the scooter to the workshop after confirmation', async () => {
    renderPage()
    await lookUpByHand('SC-0203')
    await userEvent.click(await screen.findByRole('button', { name: 'Pobierz do vana' }))

    const dialog = await screen.findByRole('dialog', { name: 'Pobrać do vana?' })
    await userEvent.click(within(dialog).getByRole('button', { name: 'Potwierdź' }))

    expect(
      await screen.findByText('Hulajnoga pobrana do vana. Status: W serwisie.'),
    ).toBeInTheDocument()
  })

  it('shows the conflict message when the scooter cannot be picked up', async () => {
    server.use(
      http.post('/api/service/scooters/:id/pickup', () =>
        apiError(409, 'KONFLIKT', 'Hulajnoga jest w trakcie jazdy – nie można jej odebrać.'),
      ),
    )
    renderPage()
    await lookUpByHand('SC-0203')
    await userEvent.click(await screen.findByRole('button', { name: 'Pobierz do vana' }))

    const dialog = await screen.findByRole('dialog', { name: 'Pobrać do vana?' })
    await userEvent.click(within(dialog).getByRole('button', { name: 'Potwierdź' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Hulajnoga jest w trakcie jazdy – nie można jej odebrać.',
    )
    expect(screen.getByRole('heading', { name: 'Wykryto: SC-0203' })).toBeInTheDocument()
  })
})

describe('ScannerPage – camera fallback', () => {
  it('explains a denied camera and still allows the manual lookup', async () => {
    qrMock.start.mockRejectedValueOnce(
      Object.assign(new Error('Permission denied'), { name: 'NotAllowedError' }),
    )
    renderPage()

    expect(await screen.findByRole('alert')).toHaveTextContent('Brak dostępu do aparatu')

    await lookUpByHand('SC-0203')
    expect(await foundHeading('SC-0203')).toBeInTheDocument()
  })
})

describe('ScannerPage – desktop (lg)', () => {
  beforeEach(() => stubViewport(true))
  afterEach(() => vi.unstubAllGlobals())

  it('shows the typed code as the primary path, without the "Wpisz ID ręcznie" toggle', async () => {
    renderPage()

    expect(screen.queryByRole('button', { name: 'Wpisz ID ręcznie' })).toBeNull()
    expect(screen.getByLabelText('ID hulajnogi (kod QR)')).toBeInTheDocument()
    expect(screen.getByRole('region', { name: 'Wizjer skanera kodów QR' })).toBeInTheDocument()
  })

  it('looks up a typed code straight from the form', async () => {
    renderPage()

    await userEvent.type(screen.getByLabelText('ID hulajnogi (kod QR)'), 'SC-0203')
    await userEvent.click(screen.getByRole('button', { name: 'Szukaj' }))

    expect(await foundHeading('SC-0203')).toBeInTheDocument()
  })

  it('has no axe violations', async () => {
    renderPage()

    await screen.findByLabelText('ID hulajnogi (kod QR)')
    await expectNoAxeViolations()
  })
})
