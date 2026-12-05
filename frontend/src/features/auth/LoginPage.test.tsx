import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { describe, expect, it, vi } from 'vitest'
import type { Rola } from '../../api/types'
import { apiError, loggedInAs, userFixture } from '../../test/fixtures/auth'
import { renderApp } from '../../test/render'
import { server } from '../../test/server'
import { expectNoAxeViolations } from '../../test/a11y'

vi.mock('react-leaflet', () => import('../../test/mockReactLeaflet'))

async function submit(login = 'jan@example.com', haslo = 'correct-horse-battery') {
  await userEvent.type(await screen.findByLabelText('E-mail lub login'), login)
  await userEvent.type(screen.getByLabelText('Hasło'), haslo)
  await userEvent.click(screen.getByRole('button', { name: 'Zaloguj się' }))
}

/** Login handler that answers with `rola` and makes `me` follow (as the real session would). */
function loginAs(rola: Rola) {
  const user = userFixture(rola)
  let body: unknown
  server.use(
    http.post('/api/auth/login', async ({ request }) => {
      body = await request.json()
      return HttpResponse.json(user)
    }),
  )
  return () => body
}

describe('LoginPage', () => {
  it.each([
    ['klient', '/logowanie', 'Mapa'],
    ['serwisant', '/logowanie', 'Mapa operacyjna'],
    ['administrator', '/logowanie', 'Dashboard'],
  ] as const)('redirects %s to their home after login', async (rola, route, heading) => {
    const sent = loginAs(rola)
    renderApp(route)
    await submit()
    expect(await screen.findByRole('heading', { level: 1, name: heading })).toBeInTheDocument()
    expect(sent()).toEqual({
      login: 'jan@example.com',
      haslo: 'correct-horse-battery',
      zapamietaj: false,
    })
  })

  it('sends zapamietaj and honours ?next= when the role may open it', async () => {
    const sent = loginAs('klient')
    renderApp('/logowanie?next=%2Fapp%2Fportfel')
    await userEvent.click(await screen.findByLabelText('Zapamiętaj mnie'))
    await submit()
    expect(await screen.findByRole('heading', { level: 1, name: 'Portfel' })).toBeInTheDocument()
    expect(sent()).toMatchObject({ zapamietaj: true })

    await expectNoAxeViolations()
  })

  it('ignores ?next= the role may not open', async () => {
    loginAs('klient')
    renderApp('/logowanie?next=%2Fadmin%2Fflota')
    await submit()
    expect(await screen.findByRole('heading', { level: 1, name: 'Mapa' })).toBeInTheDocument()
  })

  it.each([
    [401, 'NIEPRAWIDLOWE_DANE', 'Nieprawidłowy login lub hasło.'],
    [403, 'KONTO_ZABLOKOWANE', 'Twoje konto jest zablokowane. Skontaktuj się z nami.'],
    [429, 'ZA_DUZO_ZAPYTAN', 'Zbyt wiele prób logowania. Spróbuj ponownie za 10 minut.'],
  ])('shows the server message for %i', async (status, kod, komunikat) => {
    server.use(http.post('/api/auth/login', () => apiError(status, kod, komunikat)))
    renderApp('/logowanie')
    await submit('jan@example.com', 'zle-haslo-12345')
    expect(await screen.findByRole('alert')).toHaveTextContent(komunikat)
    expect(screen.getByRole('heading', { level: 1, name: 'Witaj ponownie' })).toBeInTheDocument()
  })

  it('validates empty fields without calling the API', async () => {
    let called = false
    server.use(
      http.post('/api/auth/login', () => {
        called = true
        return HttpResponse.json(userFixture())
      }),
    )
    renderApp('/logowanie')
    await userEvent.click(await screen.findByRole('button', { name: 'Zaloguj się' }))
    expect(await screen.findByText('Podaj e-mail lub login.')).toBeInTheDocument()
    expect(screen.getByText('Podaj hasło.')).toBeInTheDocument()
    expect(called).toBe(false)
  })

  it('maps server field errors (400 pola) to the inputs', async () => {
    server.use(
      http.post('/api/auth/login', () =>
        apiError(400, 'WALIDACJA', 'Nieprawidłowe dane.', { login: 'Login jest wymagany.' }),
      ),
    )
    renderApp('/logowanie')
    await submit('x', 'y')
    expect(await screen.findByText('Login jest wymagany.')).toBeInTheDocument()
  })

  it('links to registration and the guest map', async () => {
    renderApp('/logowanie')
    const main = within(await screen.findByRole('main'))
    expect(await main.findByRole('link', { name: 'Załóż konto' })).toHaveAttribute(
      'href',
      '/rejestracja',
    )
    expect(screen.getByRole('link', { name: 'Przeglądaj mapę jako gość' })).toHaveAttribute(
      'href',
      '/mapa',
    )
  })

  it('redirects an already logged-in user home', async () => {
    server.use(...loggedInAs('serwisant'))
    renderApp('/logowanie')
    expect(
      await screen.findByRole('heading', { level: 1, name: 'Mapa operacyjna' }),
    ).toBeInTheDocument()
  })
})
