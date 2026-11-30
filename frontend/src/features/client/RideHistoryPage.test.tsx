import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http } from 'msw'
import { beforeEach, describe, expect, it } from 'vitest'
import { apiError, loggedInAs } from '../../test/fixtures/auth'
import { catalogHandlers } from '../../test/fixtures/catalog'
import {
  manyRidesFixture,
  rideHistoryHandler,
  rideHistoryHandlers,
} from '../../test/fixtures/rideHistory'
import { renderApp } from '../../test/render'
import { server } from '../../test/server'

beforeEach(() => {
  server.use(...loggedInAs('klient'), ...catalogHandlers, ...rideHistoryHandlers)
})

const renderHistory = async (route = '/app/przejazdy') => {
  renderApp(route)
  return screen.findByRole('heading', { level: 1, name: 'Historia przejazdów' })
}

/** The section that groups the rides of one day, found by its heading. */
const day = (name: string | RegExp) =>
  within(screen.getByRole('heading', { level: 2, name }).closest('section') as HTMLElement)

describe('RideHistoryPage', () => {
  it('shows the period summary and the rides grouped by day', async () => {
    await renderHistory()

    expect(await screen.findByTestId('stat-liczba')).toHaveTextContent(/^4$/)
    expect(screen.getByTestId('stat-km')).toHaveTextContent(/^18,5\skm$/)
    expect(screen.getByTestId('stat-kwota')).toHaveTextContent(/^66,80\szł$/)

    const today = day('Dziś')
    expect(today.getByText('08:12')).toBeInTheDocument()
    expect(today.getByText('Kazimierz → Rynek Główny')).toBeInTheDocument()
    expect(today.getByText('14 min')).toBeInTheDocument()
    expect(today.getByText('3,1 km')).toBeInTheDocument()
    expect(today.getByText('11,25 zł')).toBeInTheDocument()

    expect(day('Wczoraj').getByText('AGH → Bronowice')).toBeInTheDocument()
    expect(day(/^12 lis/).getByText('Podgórze → Poza strefą')).toBeInTheDocument()
  })

  it('marks a ride with an extra charge with a penalty badge', async () => {
    await renderHistory()
    expect(await screen.findByText('Kara 10 zł')).toBeInTheDocument()
    expect(screen.getAllByText(/^Kara /)).toHaveLength(1)
  })

  it('switches the period: sends okres, updates the chips and the summary', async () => {
    const requests: (string | null)[] = []
    server.use(rideHistoryHandler({}, ({ okres }) => requests.push(okres)))
    await renderHistory()
    await screen.findByTestId('stat-liczba')

    const chip = (name: string) => screen.getByRole('button', { name })
    expect(chip('Ten miesiąc')).toHaveAttribute('aria-pressed', 'true')

    await userEvent.click(chip('Poprzedni'))
    expect(await screen.findByTestId('stat-kwota')).toHaveTextContent(/^4,50\szł$/)
    expect(screen.getByTestId('stat-liczba')).toHaveTextContent(/^1$/)
    expect(screen.getByTestId('stat-km')).toHaveTextContent(/^2\skm$/)
    expect(chip('Poprzedni')).toHaveAttribute('aria-pressed', 'true')
    expect(chip('Ten miesiąc')).toHaveAttribute('aria-pressed', 'false')
    expect(requests).toContain('poprzedni_miesiac')

    await userEvent.click(chip('Wszystkie'))
    await waitFor(() => expect(screen.getByTestId('stat-liczba')).toHaveTextContent(/^5$/))
    expect(requests.at(-1)).toBe('wszystkie')
  })

  it('falls back to "Ten miesiąc" for an unknown okres in the URL', async () => {
    await renderHistory('/app/przejazdy?okres=zly')
    expect(await screen.findByTestId('stat-liczba')).toHaveTextContent(/^4$/)
    expect(screen.getByRole('button', { name: 'Ten miesiąc' })).toHaveAttribute(
      'aria-pressed',
      'true',
    )
  })

  it('loads more rides with "Pokaż więcej" and hides it on the last page', async () => {
    server.use(rideHistoryHandler({ ten_miesiac: manyRidesFixture(25) }))
    await renderHistory()

    expect(await screen.findByTestId('stat-liczba')).toHaveTextContent(/^25$/)
    expect(screen.getAllByRole('listitem')).toHaveLength(20)

    await userEvent.click(screen.getByRole('button', { name: 'Pokaż więcej' }))
    await waitFor(() => expect(screen.getAllByRole('listitem')).toHaveLength(25))
    expect(screen.queryByRole('button', { name: 'Pokaż więcej' })).not.toBeInTheDocument()
  })

  it('shows an empty state with a link to the map', async () => {
    server.use(rideHistoryHandler({ ten_miesiac: [] }))
    await renderHistory()

    expect(await screen.findByText('Nie masz jeszcze przejazdów')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Przejdź do mapy' })).toHaveAttribute('href', '/app')
    expect(screen.getByTestId('stat-liczba')).toHaveTextContent(/^0$/)
  })

  it('shows an error state and retries', async () => {
    server.use(http.get('/api/me/rides', () => apiError(500, 'BLAD_SERWERA', 'Błąd serwera.')))
    await renderHistory()

    expect(await screen.findByText('Nie udało się pobrać historii przejazdów.')).toBeInTheDocument()

    server.use(...rideHistoryHandlers)
    await userEvent.click(screen.getByRole('button', { name: 'Spróbuj ponownie' }))
    expect(await screen.findByTestId('stat-liczba')).toHaveTextContent(/^4$/)
  })
})
