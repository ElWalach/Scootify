import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { catalogHandlers } from '../../test/fixtures/catalog'
import { uploadFile } from '../../test/files'
import { reportFixture, reportHandlers } from '../../test/fixtures/reports'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import ReportFaultPage from './ReportFaultPage'
import { expectNoAxeViolations } from '../../test/a11y'

const apiError = (status: number, kod: string, komunikat: string, pola = {}) =>
  HttpResponse.json({ blad: { kod, komunikat, pola } }, { status })

const png = (name = 'usterka.png', size = 4) => uploadFile(name, 'image/png', size)

const renderPage = (route = '/app/zglos-usterke') =>
  renderWithProviders(<ReportFaultPage />, { route })

const submit = (user: ReturnType<typeof userEvent.setup>) =>
  user.click(screen.getByRole('button', { name: 'Wyślij zgłoszenie' }))

beforeEach(() => {
  server.use(...catalogHandlers, ...reportHandlers)
  URL.createObjectURL = vi.fn(() => 'blob:preview')
  URL.revokeObjectURL = vi.fn()
})

describe('ReportFaultPage – scooter prefill', () => {
  it('defaults to the scooter of the last ride', async () => {
    renderPage()
    expect(await screen.findByText('SC-0427')).toBeInTheDocument()
    expect(screen.getByText('Ostatni przejazd')).toBeInTheDocument()

    await expectNoAxeViolations()
  })

  it('prefers the ?hulajnoga= id over the last ride', async () => {
    renderPage('/app/zglos-usterke?hulajnoga=3')
    expect(await screen.findByText('SC-0158')).toBeInTheDocument()
    expect(screen.getByText('Wybrana hulajnoga')).toBeInTheDocument()
  })

  it('asks for a code when the user has never ridden (204)', async () => {
    server.use(http.get('/api/me/last-scooter', () => new HttpResponse(null, { status: 204 })))
    renderPage()
    expect(await screen.findByLabelText('Kod hulajnogi')).toBeInTheDocument()
  })

  it('lets the user switch to typing a code ("Zmień") and sends it as kodQr', async () => {
    let body: unknown
    server.use(
      http.post('/api/reports', async ({ request }) => {
        body = await request.json()
        return HttpResponse.json(reportFixture({ hulajnoga: { id: 4, kodQr: 'SC-0872' } }), {
          status: 201,
        })
      }),
    )
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Zmień' }))
    await user.type(screen.getByLabelText('Kod hulajnogi'), 'SC-0872')
    await user.click(screen.getByRole('button', { name: 'Oświetlenie' }))
    await submit(user)

    expect(await screen.findByRole('heading', { name: 'Zgłoszenie wysłane' })).toBeInTheDocument()
    expect(body).toEqual({ kodQr: 'SC-0872', kategoria: 'oswietlenie', niezdatna: false })
  })
})

describe('ReportFaultPage – validation', () => {
  it('requires a category and does not call the API', async () => {
    let calls = 0
    server.use(
      http.post('/api/reports', () => {
        calls += 1
        return HttpResponse.json(reportFixture(), { status: 201 })
      }),
    )
    const user = userEvent.setup()
    renderPage()
    await screen.findByText('SC-0427')
    await submit(user)

    expect(await screen.findByText('Wybierz rodzaj usterki.')).toBeInTheDocument()
    expect(calls).toBe(0)
  })

  it('requires a description for "Inne"', async () => {
    const user = userEvent.setup()
    renderPage()
    await screen.findByText('SC-0427')
    await user.click(screen.getByRole('button', { name: 'Inne' }))
    await submit(user)

    expect(await screen.findByText('Opisz problem, gdy wybierasz „Inne”.')).toBeInTheDocument()
    expect(screen.getByLabelText('Opis problemu (wymagany)')).toHaveAttribute(
      'aria-invalid',
      'true',
    )
  })

  it('requires a scooter code when none can be prefilled', async () => {
    server.use(http.get('/api/me/last-scooter', () => new HttpResponse(null, { status: 204 })))
    const user = userEvent.setup()
    renderPage()
    await screen.findByLabelText('Kod hulajnogi')
    await user.click(screen.getByRole('button', { name: 'Przebita opona' }))
    await submit(user)

    expect(await screen.findByText('Podaj kod hulajnogi, np. SC-0427.')).toBeInTheDocument()
  })

  it.each([
    ['wrong type', uploadFile('a.gif', 'image/gif')],
    ['over 5 MB', png('big.png', 5 * 1024 * 1024 + 1)],
  ])('rejects a photo that is %s', async (_, file) => {
    const user = userEvent.setup({ applyAccept: false })
    renderPage()
    await screen.findByText('SC-0427')
    await user.upload(screen.getByLabelText('Plik zdjęcia'), file)

    expect(await screen.findByRole('alert')).toHaveTextContent('JPG lub PNG o rozmiarze do 5 MB')
    expect(screen.queryByAltText('Podgląd zdjęcia usterki')).not.toBeInTheDocument()
  })
})

describe('ReportFaultPage – submit', () => {
  it('creates the report, uploads the photo as multipart and shows priority and status', async () => {
    let body: unknown
    let uploaded: FormDataEntryValue | null = null
    let contentType: string | null = null
    let csrf: string | null = null
    server.use(
      http.post('/api/reports', async ({ request }) => {
        body = await request.json()
        return HttpResponse.json(reportFixture({ niezdatna: true }), { status: 201 })
      }),
      http.post('/api/reports/:id/photo', async ({ request, params }) => {
        csrf = request.headers.get('x-requested-with')
        contentType = request.headers.get('content-type')
        uploaded = (await request.formData()).get('zdjecie')
        return HttpResponse.json(
          reportFixture({ id: Number(params.id), zdjecie: 'x.png', niezdatna: true }),
        )
      }),
    )
    const user = userEvent.setup()
    renderPage()
    await screen.findByText('SC-0427')
    await user.click(screen.getByRole('button', { name: 'Uszkodzony hamulec' }))
    await user.type(screen.getByLabelText('Opis problemu'), '  Hamulec nie reaguje ')
    await user.upload(screen.getByLabelText('Plik zdjęcia'), png())
    expect(screen.getByAltText('Podgląd zdjęcia usterki')).toBeInTheDocument()
    await user.click(screen.getByLabelText(/Pojazd niezdatny do jazdy/))
    await submit(user)

    expect(await screen.findByRole('heading', { name: 'Zgłoszenie wysłane' })).toBeInTheDocument()
    expect(body).toEqual({
      hulajnogaId: 1,
      kategoria: 'hamulec',
      opis: 'Hamulec nie reaguje',
      niezdatna: true,
    })
    expect(contentType).toMatch(/^multipart\/form-data; boundary=/)
    expect(uploaded).not.toBeNull() // field `zdjecie` is present
    expect(csrf).toBe('XMLHttpRequest')
    expect(screen.getByText('Pilne')).toBeInTheDocument()
    expect(screen.getByText('Nowe')).toBeInTheDocument()
    expect(screen.getByText(/zniknie z mapy/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Moje zgłoszenia' })).toHaveAttribute(
      'href',
      '/app/zgloszenia',
    )
  })

  it('still shows success when only the photo upload fails', async () => {
    server.use(http.post('/api/reports/:id/photo', () => apiError(400, 'WALIDACJA', 'Zły plik.')))
    const user = userEvent.setup()
    renderPage()
    await screen.findByText('SC-0427')
    await user.click(screen.getByRole('button', { name: 'Rozładowana bateria' }))
    await user.upload(screen.getByLabelText('Plik zdjęcia'), png())
    await submit(user)

    expect(await screen.findByRole('heading', { name: 'Zgłoszenie wysłane' })).toBeInTheDocument()
    expect(screen.getByRole('alert')).toHaveTextContent('nie udało się dodać zdjęcia')
  })

  it('maps a server 404 for an unknown code onto the code field', async () => {
    server.use(
      http.get('/api/me/last-scooter', () => new HttpResponse(null, { status: 204 })),
      http.post('/api/reports', () => apiError(404, 'NIE_ZNALEZIONO', 'Nie znaleziono hulajnogi.')),
    )
    const user = userEvent.setup()
    renderPage()
    await user.type(await screen.findByLabelText('Kod hulajnogi'), 'SC-9999')
    await user.click(screen.getByRole('button', { name: 'Inne' }))
    await user.type(screen.getByLabelText('Opis problemu (wymagany)'), 'Coś nie tak')
    await submit(user)

    expect(await screen.findByText('Nie znaleziono hulajnogi.')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Zgłoszenie wysłane' })).not.toBeInTheDocument()
  })

  it('shows a general error banner for other failures and keeps the form', async () => {
    server.use(http.post('/api/reports', () => apiError(500, 'BLAD_SERWERA', 'Błąd serwera.')))
    const user = userEvent.setup()
    renderPage()
    await screen.findByText('SC-0427')
    await user.click(screen.getByRole('button', { name: 'Przebita opona' }))
    await submit(user)

    await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent('Błąd serwera.'))
    expect(screen.getByRole('button', { name: 'Wyślij zgłoszenie' })).toBeEnabled()
  })
})
