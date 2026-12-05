import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http } from 'msw'
import { beforeEach, describe, expect, it } from 'vitest'
import { adminUserFixture, adminUsersHandlers } from '../../test/fixtures/admin/users'
import { apiError, loggedInAs, userFixture } from '../../test/fixtures/auth'
import { renderApp } from '../../test/render'
import { server } from '../../test/server'
import { expectNoAxeViolations } from '../../test/a11y'

let store: ReturnType<typeof adminUsersHandlers>

beforeEach(() => {
  store = adminUsersHandlers()
  // The logged-in administrator is user id 1 ("Anna Admin") – the own row in the fixtures.
  server.use(...loggedInAs(userFixture('administrator')), ...store.handlers)
})

const renderUsers = async () => {
  renderApp('/admin/uzytkownicy')
  return screen.findByRole('table', { name: 'Użytkownicy' })
}

/** The table row that contains the user's name button. */
function rowOf(name: string) {
  const row = screen.getByRole('button', { name }).closest('tr')
  if (!row) throw new Error(`no table row for ${name}`)
  return within(row)
}

describe('UsersPage – list', () => {
  it('shows role, rides, balance and status for each user', async () => {
    await renderUsers()

    const jan = rowOf('Jan Kowalski')
    expect(jan.getByText('Klient')).toBeInTheDocument()
    expect(jan.getByText('23')).toBeInTheDocument()
    expect(jan.getByText(/^48,20\szł$/)).toBeInTheDocument()
    expect(jan.getByText('Aktywny')).toBeInTheDocument()

    const tomasz = rowOf('Tomasz Wójcik')
    expect(tomasz.getByText('Serwisant')).toBeInTheDocument()
    expect(tomasz.getAllByText('—')).toHaveLength(2)

    const krzysztof = rowOf('Krzysztof Dąbrowski')
    expect(krzysztof.getByText('Zablokowany')).toBeInTheDocument()
    expect(krzysztof.getByText(/^−21,28\szł$/)).toBeInTheDocument()

    expect(screen.getByText('Pokazano 1–6 z 6 użytkowników')).toBeInTheDocument()

    await expectNoAxeViolations()
  })

  it('filters by role with the role chips', async () => {
    await renderUsers()

    const serwisanci = screen.getByRole('button', { name: 'Serwisanci' })
    await userEvent.click(serwisanci)

    expect(serwisanci).toHaveAttribute('aria-pressed', 'true')
    await waitFor(() =>
      expect(screen.queryByRole('button', { name: 'Jan Kowalski' })).not.toBeInTheDocument(),
    )
    expect(screen.getByRole('button', { name: 'Tomasz Wójcik' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Ewa Mazur' })).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Wszyscy' }))
    expect(await screen.findByRole('button', { name: 'Jan Kowalski' })).toBeInTheDocument()
  })

  it('filters blocked accounts with the "Zablokowani" chip', async () => {
    await renderUsers()

    const blocked = screen.getByRole('button', { name: 'Zablokowani' })
    await userEvent.click(blocked)

    expect(blocked).toHaveAttribute('aria-pressed', 'true')
    await waitFor(() =>
      expect(screen.queryByRole('button', { name: 'Jan Kowalski' })).not.toBeInTheDocument(),
    )
    expect(screen.getByRole('button', { name: 'Krzysztof Dąbrowski' })).toBeInTheDocument()
  })

  it('searches by name, e-mail or phone after a short pause (Polish letters too)', async () => {
    await renderUsers()

    await userEvent.type(screen.getByRole('searchbox', { name: 'Szukaj użytkowników' }), 'WÓJCIK')

    await waitFor(() =>
      expect(screen.queryByRole('button', { name: 'Jan Kowalski' })).not.toBeInTheDocument(),
    )
    expect(screen.getByRole('button', { name: 'Tomasz Wójcik' })).toBeInTheDocument()
  })

  it('shows an empty state when no user matches the filters', async () => {
    await renderUsers()

    await userEvent.type(
      screen.getByRole('searchbox', { name: 'Szukaj użytkowników' }),
      'nikt-taki',
    )

    expect(await screen.findByRole('heading', { name: 'Brak użytkowników' })).toBeInTheDocument()
  })

  it('pages through the list 20 users at a time', async () => {
    const many = Array.from({ length: 25 }, (_, i) =>
      adminUserFixture({
        id: 100 + i,
        login: `klient${i}@mail.pl`,
        imieNazwisko: `Klient Numer ${i + 1}`,
        email: `klient${i}@mail.pl`,
      }),
    )
    store = adminUsersHandlers(many)
    server.use(...store.handlers)
    await renderUsers()

    expect(screen.getByText('Pokazano 1–20 z 25 użytkowników')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Strona 2' }))

    expect(await screen.findByText('Pokazano 21–25 z 25 użytkowników')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Klient Numer 25' })).toBeInTheDocument()
  })

  it('shows an error state with retry when the list cannot be loaded', async () => {
    server.use(
      http.get('/api/admin/users', () =>
        apiError(500, 'BLAD_SERWERA', 'Coś poszło nie tak. Spróbuj ponownie.'),
      ),
    )
    renderApp('/admin/uzytkownicy')

    expect(await screen.findByText('Nie udało się pobrać listy użytkowników.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Spróbuj ponownie' })).toBeInTheDocument()
  })
})

describe('UsersPage – row actions', () => {
  it('disables every action on the own row, with a tooltip', async () => {
    await renderUsers()

    const own = rowOf('Anna Admin')
    for (const label of [
      'Uprawnienia: Anna Admin',
      'Zablokuj konto: Anna Admin',
      'Usuń konto: Anna Admin',
    ]) {
      const button = own.getByRole('button', { name: label })
      expect(button).toBeDisabled()
      expect(button).toHaveAttribute('title', 'Nie możesz zmienić własnego konta')
    }
    expect(
      rowOf('Jan Kowalski').getByRole('button', { name: 'Zablokuj konto: Jan Kowalski' }),
    ).toBeEnabled()
  })

  it('blocks a user only after confirmation', async () => {
    await renderUsers()
    const jan = rowOf('Jan Kowalski')

    await userEvent.click(jan.getByRole('button', { name: 'Zablokuj konto: Jan Kowalski' }))
    let dialog = await screen.findByRole('dialog')
    expect(within(dialog).getByRole('heading', { name: 'Zablokować konto?' })).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: 'Anuluj' }))
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    expect(store.writes).toHaveLength(0)

    await userEvent.click(jan.getByRole('button', { name: 'Zablokuj konto: Jan Kowalski' }))
    dialog = await screen.findByRole('dialog')
    await userEvent.click(within(dialog).getByRole('button', { name: 'Zablokuj' }))

    expect(await screen.findByText('Zablokowano konto: Jan Kowalski.')).toBeInTheDocument()
    expect(store.writes).toEqual([{ method: 'PATCH', id: 9, body: { zablokowany: true } }])
    await waitFor(() => expect(rowOf('Jan Kowalski').getByText('Zablokowany')).toBeInTheDocument())
  })

  it('unblocks a blocked user after confirmation', async () => {
    await renderUsers()
    await userEvent.click(
      rowOf('Krzysztof Dąbrowski').getByRole('button', {
        name: 'Odblokuj konto: Krzysztof Dąbrowski',
      }),
    )

    const dialog = await screen.findByRole('dialog')
    expect(within(dialog).getByRole('heading', { name: 'Odblokować konto?' })).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: 'Odblokuj' }))

    await waitFor(() =>
      expect(rowOf('Krzysztof Dąbrowski').getByText('Aktywny')).toBeInTheDocument(),
    )
    expect(store.writes).toEqual([{ method: 'PATCH', id: 5, body: { zablokowany: false } }])
  })

  it('changes the role through a select and a confirm button', async () => {
    await renderUsers()
    await userEvent.click(
      rowOf('Jan Kowalski').getByRole('button', { name: 'Uprawnienia: Jan Kowalski' }),
    )

    const dialog = await screen.findByRole('dialog')
    const confirm = within(dialog).getByRole('button', { name: 'Zapisz rolę' })
    expect(confirm).toBeDisabled() // nothing changed yet

    await userEvent.selectOptions(within(dialog).getByLabelText('Nowa rola'), 'serwisant')
    expect(confirm).toBeEnabled()
    await userEvent.click(confirm)

    expect(
      await screen.findByText('Zmieniono rolę: Jan Kowalski na Serwisant.'),
    ).toBeInTheDocument()
    expect(store.writes).toEqual([{ method: 'PATCH', id: 9, body: { rola: 'serwisant' } }])
    await waitFor(() => expect(rowOf('Jan Kowalski').getByText('Serwisant')).toBeInTheDocument())
  })

  it('deletes an account after confirmation', async () => {
    await renderUsers()
    await userEvent.click(rowOf('Ewa Mazur').getByRole('button', { name: 'Usuń konto: Ewa Mazur' }))

    const dialog = await screen.findByRole('dialog')
    expect(within(dialog).getByRole('heading', { name: 'Usunąć konto?' })).toBeInTheDocument()
    await userEvent.click(within(dialog).getByRole('button', { name: 'Usuń konto' }))

    expect(await screen.findByText('Usunięto konto: Ewa Mazur.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Ewa Mazur' })).not.toBeInTheDocument()
  })

  it('shows the 409 message when the account has history and cannot be deleted', async () => {
    server.use(
      http.delete('/api/admin/users/:id', () =>
        apiError(409, 'KONFLIKT', 'Użytkownik ma historię – zablokuj konto zamiast usuwać.'),
      ),
    )
    await renderUsers()
    await userEvent.click(
      rowOf('Jan Kowalski').getByRole('button', { name: 'Usuń konto: Jan Kowalski' }),
    )

    const dialog = await screen.findByRole('dialog')
    await userEvent.click(within(dialog).getByRole('button', { name: 'Usuń konto' }))

    expect(await within(dialog).findByRole('alert')).toHaveTextContent(
      'Użytkownik ma historię – zablokuj konto zamiast usuwać.',
    )
    expect(screen.getByRole('button', { name: 'Jan Kowalski' })).toBeInTheDocument()
  })
})

describe('UsersPage – user details', () => {
  it('opens the detail with the last rides and transaction totals', async () => {
    await renderUsers()
    await userEvent.click(screen.getByRole('button', { name: 'Jan Kowalski' }))

    const dialog = await screen.findByRole('dialog')
    expect(
      within(dialog).getByRole('heading', { name: 'Szczegóły użytkownika' }),
    ).toBeInTheDocument()
    expect(await within(dialog).findByText('SC-0427')).toBeInTheDocument()
    expect(within(dialog).getByText('Nieopłacony', { exact: false })).toBeInTheDocument()
    expect(within(dialog).getByText(/36,90\szł/)).toBeInTheDocument()
  })

  it('shows an error inside the detail when it cannot be loaded', async () => {
    server.use(
      http.get('/api/admin/users/:id', () =>
        apiError(500, 'BLAD_SERWERA', 'Coś poszło nie tak. Spróbuj ponownie.'),
      ),
    )
    await renderUsers()
    await userEvent.click(screen.getByRole('button', { name: 'Jan Kowalski' }))

    const dialog = await screen.findByRole('dialog')
    expect(
      await within(dialog).findByText('Nie udało się pobrać danych użytkownika.'),
    ).toBeInTheDocument()
  })
})

describe('UsersPage – create account', () => {
  const openCreate = async () => {
    await renderUsers()
    await userEvent.click(screen.getByRole('button', { name: 'Dodaj użytkownika' }))
    return screen.findByRole('dialog')
  }

  it('validates the fields before sending anything', async () => {
    const dialog = await openCreate()
    await userEvent.click(within(dialog).getByRole('button', { name: 'Dodaj konto' }))

    expect(
      await within(dialog).findByText('Imię i nazwisko musi mieć od 3 do 80 znaków.'),
    ).toBeInTheDocument()
    expect(within(dialog).getByText('Podaj poprawny adres e-mail.')).toBeInTheDocument()
    expect(
      within(dialog).getByText('Podaj poprawny numer telefonu, np. +48 600 100 200.'),
    ).toBeInTheDocument()
    expect(store.writes).toHaveLength(0)

    await userEvent.type(within(dialog).getByLabelText('Hasło'), 'krotkie')
    await userEvent.click(within(dialog).getByRole('button', { name: 'Dodaj konto' }))
    expect(
      await within(dialog).findByText('Hasło musi mieć co najmniej 12 znaków.'),
    ).toBeInTheDocument()
    expect(store.writes).toHaveLength(0)
  })

  it('creates a service account and reports it', async () => {
    const dialog = await openCreate()
    await userEvent.type(within(dialog).getByLabelText('Imię i nazwisko'), 'Piotr Serwis')
    await userEvent.type(within(dialog).getByLabelText('E-mail'), 'piotr@example.com')
    await userEvent.type(within(dialog).getByLabelText('Telefon'), '+48 600 700 800')
    await userEvent.type(within(dialog).getByLabelText('Hasło'), 'correct-horse-battery')
    await userEvent.selectOptions(within(dialog).getByLabelText('Rola'), 'serwisant')
    await userEvent.click(within(dialog).getByRole('button', { name: 'Dodaj konto' }))

    expect(await screen.findByText('Dodano konto: Piotr Serwis.')).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(store.writes).toEqual([
      {
        method: 'POST',
        body: {
          imieNazwisko: 'Piotr Serwis',
          email: 'piotr@example.com',
          telefon: '+48 600 700 800',
          haslo: 'correct-horse-battery',
          rola: 'serwisant',
        },
      },
    ])
  })

  it('shows the server e-mail conflict under the e-mail field', async () => {
    server.use(
      http.post('/api/admin/users', () =>
        apiError(409, 'KONFLIKT', 'Konto z tym adresem e-mail już istnieje.', {
          email: 'Konto z tym adresem e-mail już istnieje.',
        }),
      ),
    )
    const dialog = await openCreate()
    await userEvent.type(within(dialog).getByLabelText('Imię i nazwisko'), 'Piotr Serwis')
    await userEvent.type(within(dialog).getByLabelText('E-mail'), 'anna.nowak@scootify.pl')
    await userEvent.type(within(dialog).getByLabelText('Telefon'), '+48 600 700 800')
    await userEvent.type(within(dialog).getByLabelText('Hasło'), 'correct-horse-battery')
    await userEvent.click(within(dialog).getByRole('button', { name: 'Dodaj konto' }))

    expect(
      await within(dialog).findByText('Konto z tym adresem e-mail już istnieje.'),
    ).toBeInTheDocument()
    expect(within(dialog).getByLabelText('E-mail')).toHaveAttribute('aria-invalid', 'true')
    expect(screen.getByRole('dialog')).toBeInTheDocument()
  })
})
