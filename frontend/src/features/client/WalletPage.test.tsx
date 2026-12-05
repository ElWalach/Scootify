import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { beforeEach, describe, expect, it } from 'vitest'
import { catalogHandlers, pageOf } from '../../test/fixtures/catalog'
import { accountHandlers, transactionFixture, walletFixture } from '../../test/fixtures/account'
import { apiError, loggedInAs } from '../../test/fixtures/auth'
import { renderApp } from '../../test/render'
import { server } from '../../test/server'
import { expectNoAxeViolations } from '../../test/a11y'

beforeEach(() => {
  server.use(...loggedInAs('klient'), ...catalogHandlers, ...accountHandlers)
})

/** Wallet whose balance follows top-ups / purchases, like the real backend. */
function statefulWallet(initial = 48.2) {
  let saldo = initial
  const bodies: unknown[] = []
  server.use(
    http.get('/api/me/wallet', () => HttpResponse.json(walletFixture({ saldo }))),
    http.post('/api/me/wallet/topup', async ({ request }) => {
      const body = (await request.json()) as { kwota: number }
      bodies.push(body)
      saldo = Math.round((saldo + body.kwota) * 100) / 100
      return HttpResponse.json({ saldo })
    }),
  )
  return bodies
}

/** Accessible names keep the no-break space of formatted money, so match any whitespace. */
const topUpName = (amount: string) => new RegExp(`^Doładuj ${amount.replace(' ', '\\s')}$`)

const renderWallet = (route = '/app/portfel') => {
  renderApp(route)
  return screen.findByTestId('balance')
}

async function confirmTopUp() {
  const dialog = await screen.findByRole('dialog')
  expect(within(dialog).getByText(/•••• 4242/)).toBeInTheDocument()
  await userEvent.click(within(dialog).getByRole('button', { name: 'Potwierdź' }))
}

describe('WalletPage', () => {
  it('shows balance, active package, card and the transaction ledger', async () => {
    const balance = await renderWallet()
    expect(balance).toHaveTextContent(/^48,20\szł$/)
    expect(screen.getByText('Pakiet 60 min: zostało 34 min')).toBeInTheDocument()
    expect(screen.getByText(/Ważny do/)).toBeInTheDocument()
    expect(screen.getByText('Visa •••• 4242')).toBeInTheDocument()

    expect(await screen.findByText('Przejazd SC-0427')).toBeInTheDocument()
    expect(screen.getByText(/^−11,25\szł$/)).toBeInTheDocument()
    expect(screen.getByText(/^\+50,00\szł$/)).toHaveClass('text-success-fg')
    expect(screen.getByText(/^−29,99\szł$/)).not.toHaveClass('text-success-fg')

    await expectNoAxeViolations()
  })

  it('quick top-up (default 50 zł) confirms, posts and updates the balance', async () => {
    const bodies = statefulWallet()
    await renderWallet()
    await userEvent.click(screen.getByRole('button', { name: topUpName('50 zł') }))
    await confirmTopUp()

    expect(await screen.findByText(/Portfel doładowany/)).toBeInTheDocument()
    expect(await screen.findByTestId('balance')).toHaveTextContent(/^98,20\szł$/)
    expect(bodies).toEqual([{ kwota: 50 }])
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('switches quick amounts and validates a custom amount (5–500, 2 decimals)', async () => {
    const bodies = statefulWallet()
    await renderWallet()
    await userEvent.click(screen.getByRole('button', { name: '20 zł' }))
    expect(screen.getByRole('button', { name: topUpName('20 zł') })).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Inna' }))
    const input = screen.getByLabelText('Kwota doładowania (zł)')
    const submit = screen.getByRole('button', { name: 'Doładuj' })

    await userEvent.click(submit)
    expect(screen.getByRole('alert')).toHaveTextContent('Podaj kwotę doładowania.')

    await userEvent.type(input, '4')
    expect(screen.getByRole('alert')).toHaveTextContent(/przedziale 5–500/)
    await userEvent.clear(input)
    await userEvent.type(input, '501')
    expect(screen.getByRole('alert')).toHaveTextContent(/przedziale 5–500/)
    await userEvent.clear(input)
    await userEvent.type(input, '10,123')
    expect(screen.getByRole('alert')).toHaveTextContent(/maksymalnie 2 miejsc/)
    await userEvent.click(submit)
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()

    await userEvent.clear(input)
    await userEvent.type(input, '12,50')
    await userEvent.click(screen.getByRole('button', { name: topUpName('12,50 zł') }))
    await confirmTopUp()
    expect(await screen.findByTestId('balance')).toHaveTextContent(/^60,70\szł$/)
    expect(bodies).toEqual([{ kwota: 12.5 }])
  })

  it('shows the server validation message in the confirm dialog and keeps it open', async () => {
    server.use(
      http.post('/api/me/wallet/topup', () =>
        apiError(400, 'WALIDACJA', 'Niepoprawna kwota.', { kwota: 'Kwota poza zakresem.' }),
      ),
    )
    await renderWallet()
    await userEvent.click(screen.getByRole('button', { name: topUpName('50 zł') }))
    await confirmTopUp()
    expect(await screen.findByText('Kwota poza zakresem.')).toBeInTheDocument()
    expect(screen.getByRole('dialog')).toBeInTheDocument()
  })

  it('lists packages from the price list (no per-minute plan) and buys one', async () => {
    let saldo = 48.2
    server.use(
      http.get('/api/me/wallet', () => HttpResponse.json(walletFixture({ saldo }))),
      http.post('/api/me/wallet/packages', async ({ request }) => {
        expect(await request.json()).toEqual({ cennikId: 2 })
        saldo = 18.21
        return HttpResponse.json(
          { saldo, aktywnyPakiet: walletFixture().aktywnyPakiet },
          { status: 201 },
        )
      }),
    )
    await renderWallet()
    expect(await screen.findByRole('button', { name: 'Kup: Abonament' })).toBeInTheDocument()
    expect(screen.queryByText('Na minutę')).not.toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Kup: Pakiet 60 min' }))
    expect(await screen.findByText('Kupiono: Pakiet 60 min.')).toBeInTheDocument()
    expect(await screen.findByTestId('balance')).toHaveTextContent(/^18,21\szł$/)
  })

  it('explains insufficient funds when buying a package (409)', async () => {
    server.use(
      http.post('/api/me/wallet/packages', () =>
        apiError(409, 'BRAK_SRODKOW', 'Za mało środków w portfelu. Doładuj konto.'),
      ),
    )
    await renderWallet()
    await userEvent.click(await screen.findByRole('button', { name: 'Kup: Abonament' }))
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Za mało środków w portfelu. Doładuj konto.',
    )
    expect(screen.getByTestId('balance')).toHaveTextContent(/^48,20\szł$/)
  })

  it('shows a badge instead of a package when none is active', async () => {
    server.use(
      http.get('/api/me/wallet', () => HttpResponse.json(walletFixture({ aktywnyPakiet: null }))),
    )
    await renderWallet()
    expect(screen.getByText('Brak aktywnego pakietu')).toBeInTheDocument()
  })

  it('loads older transactions with "Pokaż starsze"', async () => {
    server.use(
      http.get('/api/me/transactions', ({ request }) => {
        const strona = Number(new URL(request.url).searchParams.get('strona'))
        return HttpResponse.json(
          strona === 1
            ? {
                elementy: [transactionFixture({ id: 1, opis: 'Przejazd SC-0001' })],
                strona: 1,
                liczba: 1,
                razem: 2,
              }
            : {
                elementy: [transactionFixture({ id: 2, opis: 'Przejazd SC-0002' })],
                strona: 2,
                liczba: 1,
                razem: 2,
              },
        )
      }),
    )
    await renderWallet()
    expect(await screen.findByText('Przejazd SC-0001')).toBeInTheDocument()
    expect(screen.queryByText('Przejazd SC-0002')).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Pokaż starsze' }))
    expect(await screen.findByText('Przejazd SC-0002')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Pokaż starsze' })).not.toBeInTheDocument()
  })

  it('shows an empty state without transactions', async () => {
    server.use(http.get('/api/me/transactions', () => HttpResponse.json(pageOf([]))))
    await renderWallet()
    expect(await screen.findByText('Brak transakcji')).toBeInTheDocument()
  })

  it('shows an error state with retry when the wallet cannot be loaded', async () => {
    let fail = true
    server.use(
      http.get('/api/me/wallet', () =>
        fail ? apiError(500, 'BLAD_SERWERA', 'Błąd serwera.') : HttpResponse.json(walletFixture()),
      ),
    )
    renderApp('/app/portfel')
    expect(await screen.findByText('Nie udało się pobrać portfela.')).toBeInTheDocument()
    fail = false
    await userEvent.click(screen.getByRole('button', { name: 'Spróbuj ponownie' }))
    expect(await screen.findByTestId('balance')).toHaveTextContent(/^48,20\szł$/)
  })

  it('redirects to ?next= after a successful top-up', async () => {
    statefulWallet()
    await renderWallet('/app/portfel?next=%2Fapp%2Fodblokuj')
    await userEvent.click(screen.getByRole('button', { name: topUpName('50 zł') }))
    await confirmTopUp()
    expect(
      await screen.findByRole('heading', { level: 1, name: 'Odblokuj hulajnogę' }),
    ).toBeInTheDocument()
  })

  it.each(['%2Fadmin%2Fflota', 'https%3A%2F%2Fevil.example%2Fapp', '%2F%2Fevil.example'])(
    'ignores an unsafe ?next= (%s) and stays on the wallet',
    async (next) => {
      statefulWallet()
      await renderWallet(`/app/portfel?next=${next}`)
      await userEvent.click(screen.getByRole('button', { name: topUpName('50 zł') }))
      await confirmTopUp()
      expect(await screen.findByText(/Portfel doładowany/)).toBeInTheDocument()
      expect(screen.getByRole('heading', { level: 1, name: 'Portfel' })).toBeInTheDocument()
    },
  )
})
