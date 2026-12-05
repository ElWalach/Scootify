import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { beforeEach, describe, expect, it } from 'vitest'
import { apiError, loggedInAs, userFixture } from '../../test/fixtures/auth'
import { catalogHandlers } from '../../test/fixtures/catalog'
import { renderApp } from '../../test/render'
import { server } from '../../test/server'
import { expectNoAxeViolations } from '../../test/a11y'

/** `GET /api/me` answer: the user plus the notification flag. */
const profileOf = (powiadomienia = true) => ({ ...userFixture('klient'), powiadomienia })

beforeEach(() => {
  server.use(
    ...loggedInAs('klient'),
    ...catalogHandlers,
    http.get('/api/me', () => HttpResponse.json(profileOf())),
  )
})

const OLD_PASSWORD = 'stare-haslo-1234'
const NEW_PASSWORD = 'nowe-haslo-12345'

const renderProfile = () => {
  renderApp('/app/profil')
  return screen.findByRole('heading', { level: 1, name: 'Profil' })
}

const save = () => userEvent.click(screen.getByRole('button', { name: 'Zapisz zmiany' }))
const changePassword = () => userEvent.click(screen.getByRole('button', { name: 'Zmień hasło' }))

async function fillPasswords({
  obecne = OLD_PASSWORD,
  nowe = NEW_PASSWORD,
  nowe2 = nowe,
}: { obecne?: string; nowe?: string; nowe2?: string } = {}) {
  await userEvent.type(screen.getByLabelText('Obecne hasło'), obecne)
  await userEvent.type(screen.getByLabelText('Nowe hasło'), nowe)
  await userEvent.type(screen.getByLabelText('Powtórz nowe hasło'), nowe2)
}

describe('ProfilePage', () => {
  it('shows the header with initials, name, e-mail, member since and the personal data', async () => {
    await renderProfile()
    expect(screen.getByText('JK')).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 2, name: 'Jan Kowalski' })).toBeInTheDocument()
    expect(screen.getByText('klient@scootify.pl')).toBeInTheDocument()
    expect(screen.getByText('Klient od marca 2026')).toBeInTheDocument()
    expect(screen.getByLabelText('Imię i nazwisko')).toHaveValue('Jan Kowalski')
    expect(screen.getByLabelText('Telefon')).toHaveValue('+48 123 456 789')

    await expectNoAxeViolations()
  })

  it('saves the personal data, updates the displayed data and confirms', async () => {
    let body: unknown
    server.use(
      http.patch('/api/me', async ({ request }) => {
        body = await request.json()
        return HttpResponse.json({ ...profileOf(), ...(body as object) })
      }),
    )
    await renderProfile()
    const name = screen.getByLabelText('Imię i nazwisko')
    await userEvent.clear(name)
    await userEvent.type(name, 'Anna Nowak')
    await save()

    expect(await screen.findByRole('status')).toHaveTextContent('Dane zostały zapisane.')
    expect(screen.getByRole('heading', { level: 2, name: 'Anna Nowak' })).toBeInTheDocument()
    expect(screen.getByText('AN')).toBeInTheDocument()
    expect(body).toEqual({
      imieNazwisko: 'Anna Nowak',
      email: 'klient@scootify.pl',
      telefon: '+48 123 456 789',
    })
  })

  it('resets the e-mail field to the value the server saved (lower-cased)', async () => {
    server.use(
      http.patch('/api/me', async ({ request }) => {
        const body = (await request.json()) as { email: string }
        return HttpResponse.json({ ...profileOf(), email: body.email.toLowerCase() })
      }),
    )
    await renderProfile()
    const email = screen.getByLabelText('E-mail')
    await userEvent.clear(email)
    await userEvent.type(email, 'Anna.Nowak@Example.com')
    await save()

    expect(await screen.findByRole('status')).toHaveTextContent('Dane zostały zapisane.')
    expect(screen.getByLabelText('E-mail')).toHaveValue('anna.nowak@example.com')
  })

  it('shows a duplicate e-mail from the API on the e-mail field', async () => {
    server.use(
      http.patch('/api/me', () =>
        apiError(409, 'KONFLIKT', 'Dane są już używane.', {
          email: 'Ten adres e-mail jest już zajęty.',
        }),
      ),
    )
    await renderProfile()
    await save()

    expect(await screen.findByText('Ten adres e-mail jest już zajęty.')).toBeInTheDocument()
    expect(screen.getByLabelText('E-mail')).toHaveAttribute('aria-invalid', 'true')
    expect(screen.getAllByRole('alert')).toHaveLength(1)
    expect(screen.queryByRole('status')).not.toBeInTheDocument()
  })

  it('validates the personal data client-side without calling the API', async () => {
    let called = false
    server.use(
      http.patch('/api/me', () => {
        called = true
        return HttpResponse.json(profileOf())
      }),
    )
    await renderProfile()
    const email = screen.getByLabelText('E-mail')
    await userEvent.clear(email)
    await userEvent.type(email, 'nie-email')
    await save()

    expect(await screen.findByText('Podaj poprawny adres e-mail.')).toBeInTheDocument()
    expect(called).toBe(false)
  })

  it('changes the password, clears the form and confirms', async () => {
    let body: unknown
    server.use(
      http.post('/api/me/password', async ({ request }) => {
        body = await request.json()
        return new HttpResponse(null, { status: 204 })
      }),
    )
    await renderProfile()
    await fillPasswords()
    await changePassword()

    expect(await screen.findByRole('status')).toHaveTextContent('Hasło zostało zmienione.')
    expect(screen.getByLabelText('Obecne hasło')).toHaveValue('')
    expect(screen.getByLabelText('Nowe hasło')).toHaveValue('')
    expect(screen.getByLabelText('Powtórz nowe hasło')).toHaveValue('')
    expect(body).toEqual({ obecne: OLD_PASSWORD, nowe: NEW_PASSWORD, nowe2: NEW_PASSWORD })
  })

  it('shows a wrong current password on its field and keeps the form filled', async () => {
    server.use(
      http.post('/api/me/password', () =>
        apiError(400, 'WALIDACJA', 'Popraw zaznaczone pola.', {
          obecne: 'Obecne hasło jest nieprawidłowe.',
        }),
      ),
    )
    await renderProfile()
    await fillPasswords({ obecne: 'zle-haslo-123' })
    await changePassword()

    expect(await screen.findByText('Obecne hasło jest nieprawidłowe.')).toBeInTheDocument()
    expect(screen.getByLabelText('Obecne hasło')).toHaveAttribute('aria-invalid', 'true')
    expect(screen.getByLabelText('Obecne hasło')).toHaveValue('zle-haslo-123')
    expect(screen.queryByRole('status')).not.toBeInTheDocument()
  })

  it('rejects a repeat that does not match without calling the API', async () => {
    let called = false
    server.use(
      http.post('/api/me/password', () => {
        called = true
        return new HttpResponse(null, { status: 204 })
      }),
    )
    await renderProfile()
    await fillPasswords({ nowe2: 'inne-haslo-12345' })
    await changePassword()

    expect(await screen.findByText('Hasła nie są takie same.')).toBeInTheDocument()
    expect(called).toBe(false)
  })

  it('requires at least 12 characters for the new password', async () => {
    await renderProfile()
    await fillPasswords({ nowe: 'krotkie' })
    await changePassword()

    expect(
      await screen.findByText('Nowe hasło musi mieć co najmniej 12 znaków.'),
    ).toBeInTheDocument()
  })

  it('shows the saved notification setting on load (off stays off)', async () => {
    server.use(http.get('/api/me', () => HttpResponse.json(profileOf(false))))
    await renderProfile()
    expect(await screen.findByRole('switch', { name: 'Powiadomienia' })).toHaveAttribute(
      'aria-checked',
      'false',
    )
  })

  it('shows an error with retry instead of a switch when the setting cannot be loaded', async () => {
    server.use(http.get('/api/me', () => apiError(500, 'BLAD_SERWERA', 'Błąd serwera.')))
    await renderProfile()
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Nie udało się pobrać ustawienia powiadomień.',
    )
    expect(screen.queryByRole('switch')).not.toBeInTheDocument()

    server.use(http.get('/api/me', () => HttpResponse.json(profileOf(false))))
    await userEvent.click(screen.getByRole('button', { name: 'Spróbuj ponownie' }))
    expect(await screen.findByRole('switch', { name: 'Powiadomienia' })).toHaveAttribute(
      'aria-checked',
      'false',
    )
  })

  it('toggles notifications and saves the flag', async () => {
    let body: unknown
    server.use(
      http.patch('/api/me', async ({ request }) => {
        body = await request.json()
        return HttpResponse.json(profileOf(false))
      }),
    )
    await renderProfile()
    const toggle = await screen.findByRole('switch', { name: 'Powiadomienia' })
    expect(toggle).toHaveAttribute('aria-checked', 'true')

    await userEvent.click(toggle)
    await waitFor(() => expect(toggle).toHaveAttribute('aria-checked', 'false'))
    expect(body).toEqual({ powiadomienia: false })
  })

  it('keeps the last saved notification state when saving fails', async () => {
    server.use(http.patch('/api/me', () => apiError(500, 'BLAD_SERWERA', 'Błąd serwera.')))
    await renderProfile()
    const toggle = await screen.findByRole('switch', { name: 'Powiadomienia' })

    await userEvent.click(toggle)
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Nie udało się zapisać ustawienia. Spróbuj ponownie.',
    )
    expect(toggle).toHaveAttribute('aria-checked', 'true')
  })

  it('links to my reports and help', async () => {
    await renderProfile()
    expect(screen.getByRole('link', { name: 'Moje zgłoszenia' })).toHaveAttribute(
      'href',
      '/app/zgloszenia',
    )
    expect(screen.getByRole('link', { name: 'Pomoc i regulamin' })).toHaveAttribute(
      'href',
      '/pomoc',
    )
  })

  it('logs out and lands on the home page (not the login redirect)', async () => {
    let loggedOut = false
    server.use(
      http.post('/api/auth/logout', () => {
        loggedOut = true
        return new HttpResponse(null, { status: 204 })
      }),
    )
    const { router, queryClient } = renderApp('/app/profil')
    await screen.findByRole('heading', { level: 1, name: 'Profil' })
    await userEvent.click(screen.getByRole('button', { name: 'Wyloguj się' }))

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Zarządzaj flotą. Jedź dalej.' }),
    ).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/')
    await waitFor(() => expect(loggedOut).toBe(true))
    await waitFor(() => expect(queryClient.getQueryData(['me'])).toBeNull())
  })
})
