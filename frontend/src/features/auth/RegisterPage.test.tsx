import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { describe, expect, it, vi } from 'vitest'
import { apiError, loggedInAs, userFixture } from '../../test/fixtures/auth'
import { renderApp } from '../../test/render'
import { server } from '../../test/server'
import { expectNoAxeViolations } from '../../test/a11y'

vi.mock('react-leaflet', () => import('../../test/mockReactLeaflet'))

type Values = Partial<Record<'name' | 'email' | 'phone' | 'pass' | 'pass2', string>>

async function fill({
  name = 'Jan Kowalski',
  email = 'jan@example.com',
  phone = '+48 123 456 789',
  pass = 'correct-horse-battery',
  pass2 = pass,
}: Values = {}) {
  await userEvent.type(await screen.findByLabelText('Imię i nazwisko'), name)
  await userEvent.type(screen.getByLabelText('E-mail'), email)
  await userEvent.type(screen.getByLabelText('Telefon'), phone)
  await userEvent.type(screen.getByLabelText('Hasło'), pass)
  await userEvent.type(screen.getByLabelText('Powtórz hasło'), pass2)
}

const terms = () => screen.getByRole('checkbox', { name: /Akceptuję regulamin/ })
const submit = () => userEvent.click(screen.getByRole('button', { name: 'Utwórz konto' }))

describe('RegisterPage', () => {
  it('registers, auto-logs in and lands on /app', async () => {
    let body: unknown
    server.use(
      http.post('/api/auth/register', async ({ request }) => {
        body = await request.json()
        return HttpResponse.json(userFixture(), { status: 201 })
      }),
    )
    renderApp('/rejestracja')
    await fill()
    await userEvent.click(terms())
    await submit()
    expect(await screen.findByRole('heading', { level: 1, name: 'Mapa' })).toBeInTheDocument()
    expect(body).toEqual({
      imieNazwisko: 'Jan Kowalski',
      email: 'jan@example.com',
      telefon: '+48 123 456 789',
      haslo: 'correct-horse-battery',
      haslo2: 'correct-horse-battery',
      akceptacjaRegulaminu: true,
      zgodaMarketing: false,
    })

    await expectNoAxeViolations()
  })

  it('leaves marketing consent unchecked and links the terms', async () => {
    renderApp('/rejestracja')
    await screen.findByLabelText('Imię i nazwisko')
    expect(screen.getByRole('checkbox', { name: /promocjach/ })).not.toBeChecked()
    expect(terms()).not.toBeChecked()
    expect(screen.getByRole('link', { name: 'regulamin' })).toHaveAttribute(
      'href',
      '/pomoc#regulamin',
    )
  })

  it('validates the fields client-side without calling the API', async () => {
    let called = false
    server.use(
      http.post('/api/auth/register', () => {
        called = true
        return HttpResponse.json(userFixture(), { status: 201 })
      }),
    )
    renderApp('/rejestracja')
    await fill({ name: 'Jo', email: 'nie-email', phone: '12', pass: 'krotkie', pass2: 'inne' })
    await submit()
    expect(
      await screen.findByText('Imię i nazwisko musi mieć od 3 do 80 znaków.'),
    ).toBeInTheDocument()
    expect(screen.getByText('Podaj poprawny adres e-mail.')).toBeInTheDocument()
    expect(screen.getByText(/Podaj poprawny numer telefonu/)).toBeInTheDocument()
    expect(screen.getByText('Hasło musi mieć co najmniej 12 znaków.')).toBeInTheDocument()
    expect(screen.getByText('Hasła nie są takie same.')).toBeInTheDocument()
    expect(screen.getByText('Musisz zaakceptować regulamin.')).toBeInTheDocument()
    expect(called).toBe(false)
  })

  it('requires matching passwords of at least 12 characters', async () => {
    renderApp('/rejestracja')
    await fill({ pass: 'correct-horse-battery', pass2: 'correct-horse-batterz' })
    await userEvent.click(terms())
    await submit()
    expect(await screen.findByText('Hasła nie są takie same.')).toBeInTheDocument()
    expect(screen.queryByText('Hasło musi mieć co najmniej 12 znaków.')).toBeNull()
  })

  it('maps a 409 duplicate e-mail onto the e-mail field', async () => {
    server.use(
      http.post('/api/auth/register', () =>
        apiError(409, 'KONFLIKT', 'Konto z tym adresem e-mail już istnieje.', {
          email: 'Konto z tym adresem e-mail już istnieje.',
        }),
      ),
    )
    renderApp('/rejestracja')
    await fill()
    await userEvent.click(terms())
    await submit()
    const message = await screen.findByText('Konto z tym adresem e-mail już istnieje.')
    expect(message).toHaveAttribute(
      'id',
      screen.getByLabelText('E-mail').getAttribute('aria-describedby'),
    )
    expect(screen.getByLabelText('E-mail')).toHaveAttribute('aria-invalid', 'true')
    // field-level error only, no duplicate banner
    expect(screen.getAllByText('Konto z tym adresem e-mail już istnieje.')).toHaveLength(1)
  })

  it('shows a banner for errors without field details', async () => {
    server.use(
      http.post('/api/auth/register', () => apiError(500, 'BLAD_SERWERA', 'Coś poszło nie tak.')),
    )
    renderApp('/rejestracja')
    await fill()
    await userEvent.click(terms())
    await submit()
    expect(await screen.findByRole('alert')).toHaveTextContent('Coś poszło nie tak.')
  })

  it('redirects a logged-in user home', async () => {
    server.use(...loggedInAs('administrator'))
    renderApp('/rejestracja')
    expect(await screen.findByRole('heading', { level: 1, name: 'Dashboard' })).toBeInTheDocument()
  })
})
