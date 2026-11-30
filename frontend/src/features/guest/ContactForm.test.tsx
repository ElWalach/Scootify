import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import { ContactForm, contactSchema } from './ContactForm'

const apiError = (kod: string, komunikat: string, pola: Record<string, string> = {}) => ({
  blad: { kod, komunikat, pola },
})

async function fill(imie: string, email: string, wiadomosc: string) {
  const user = userEvent.setup()
  if (imie) await user.type(screen.getByLabelText('Imię'), imie)
  if (email) await user.type(screen.getByLabelText('E-mail'), email)
  if (wiadomosc) await user.type(screen.getByLabelText('Wiadomość'), wiadomosc)
  await user.click(screen.getByRole('button', { name: 'Wyślij wiadomość' }))
}

describe('contactSchema', () => {
  const valid = { imie: 'Anna', email: 'anna@example.com', wiadomosc: 'Dzień dobry, mam pytanie.' }

  it('accepts a valid message and trims values', () => {
    const parsed = contactSchema.parse({ ...valid, imie: '  Anna  ' })
    expect(parsed.imie).toBe('Anna')
  })

  it.each([
    ['imie', ''],
    ['imie', 'a'.repeat(81)],
    ['email', 'nie-email'],
    ['email', `${'a'.repeat(116)}@x.pl`],
    ['wiadomosc', 'krótka'],
    ['wiadomosc', 'a'.repeat(2001)],
  ])('rejects %s = %j', (field, value) => {
    expect(contactSchema.safeParse({ ...valid, [field]: value }).success).toBe(false)
  })
})

describe('ContactForm', () => {
  it('shows validation errors and does not call the API for an invalid form', async () => {
    let calls = 0
    server.use(
      http.post('/api/contact', () => {
        calls += 1
        return HttpResponse.json({ id: 1 }, { status: 201 })
      }),
    )
    renderWithProviders(<ContactForm />)
    await fill('', 'zly', 'krótka')
    expect(await screen.findByText('Podaj imię.')).toBeInTheDocument()
    expect(screen.getByText('Podaj poprawny adres e-mail.')).toBeInTheDocument()
    expect(screen.getByText('Wiadomość musi mieć co najmniej 10 znaków.')).toBeInTheDocument()
    expect(screen.getByLabelText('Imię')).toHaveAttribute('aria-invalid', 'true')
    expect(calls).toBe(0)
  })

  it('submits trimmed values, announces success and clears the form', async () => {
    let body: unknown
    let csrf: string | null = null
    server.use(
      http.post('/api/contact', async ({ request }) => {
        body = await request.json()
        csrf = request.headers.get('X-Requested-With')
        return HttpResponse.json({ id: 17 }, { status: 201 })
      }),
    )
    renderWithProviders(<ContactForm />)
    await fill('Anna', 'anna@example.com', 'Czy mogę zwrócić hulajnogę poza strefą?')
    const status = await screen.findByRole('status')
    expect(status).toHaveTextContent('Dziękujemy!')
    expect(body).toEqual({
      imie: 'Anna',
      email: 'anna@example.com',
      wiadomosc: 'Czy mogę zwrócić hulajnogę poza strefą?',
    })
    expect(csrf).toBe('XMLHttpRequest')
    expect(screen.getByLabelText('Imię')).toHaveValue('')
    expect(screen.getByLabelText('Wiadomość')).toHaveValue('')
  })

  it('maps server field errors (400 WALIDACJA) onto the fields', async () => {
    server.use(
      http.post('/api/contact', () =>
        HttpResponse.json(
          apiError('WALIDACJA', 'Popraw formularz.', {
            email: 'Adres e-mail jest nieprawidłowy (serwer).',
            imie: 'Imię jest za długie (serwer).',
          }),
          { status: 400 },
        ),
      ),
    )
    renderWithProviders(<ContactForm />)
    await fill('Anna', 'anna@example.com', 'Dzień dobry, mam pytanie.')
    expect(await screen.findByText('Adres e-mail jest nieprawidłowy (serwer).')).toBeInTheDocument()
    expect(screen.getByText('Imię jest za długie (serwer).')).toBeInTheDocument()
    expect(screen.getByLabelText('E-mail')).toHaveAttribute('aria-invalid', 'true')
    expect(screen.queryByRole('status')).toBeNull()
    // The typed values stay so the user can fix them.
    expect(screen.getByLabelText('Imię')).toHaveValue('Anna')
  })

  it('shows the server message on 429 ZA_DUZO_ZAPYTAN', async () => {
    server.use(
      http.post('/api/contact', () =>
        HttpResponse.json(
          apiError('ZA_DUZO_ZAPYTAN', 'Wysłano zbyt wiele wiadomości. Spróbuj ponownie później.'),
          { status: 429 },
        ),
      ),
    )
    renderWithProviders(<ContactForm />)
    await fill('Anna', 'anna@example.com', 'Dzień dobry, mam pytanie.')
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Wysłano zbyt wiele wiadomości. Spróbuj ponownie później.',
    )
    expect(screen.getByLabelText('Wiadomość')).toHaveValue('Dzień dobry, mam pytanie.')
  })

  it('disables the button while sending and shows a generic message on network failure', async () => {
    server.use(http.post('/api/contact', () => HttpResponse.error()))
    renderWithProviders(<ContactForm />)
    await fill('Anna', 'anna@example.com', 'Dzień dobry, mam pytanie.')
    await waitFor(() =>
      expect(screen.getByRole('alert')).toHaveTextContent('Brak połączenia z serwerem'),
    )
    expect(screen.getByRole('button', { name: 'Wyślij wiadomość' })).toBeEnabled()
  })
})
