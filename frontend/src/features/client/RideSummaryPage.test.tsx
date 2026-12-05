import { screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { loggedInAs } from '../../test/fixtures/auth'
import { renderApp } from '../../test/render'
import { server } from '../../test/server'
import { expectNoAxeViolations } from '../../test/a11y'

describe('RideSummaryPage', () => {
  it('after a reload (no summary in memory) links back to the history instead of crashing', async () => {
    server.use(...loggedInAs('klient'))
    renderApp('/app/przejazd/7/podsumowanie')

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Podsumowanie przejazdu' }),
    ).toBeVisible()
    expect(
      screen.getByRole('heading', { name: 'Nie mamy szczegółów tego przejazdu' }),
    ).toBeVisible()
    expect(screen.getByRole('link', { name: 'Historia przejazdów' })).toHaveAttribute(
      'href',
      '/app/przejazdy',
    )

    await expectNoAxeViolations()
  })

  it('handles a non-numeric ride id the same way', async () => {
    server.use(...loggedInAs('klient'))
    renderApp('/app/przejazd/abc/podsumowanie')

    expect(
      await screen.findByRole('heading', { name: 'Nie mamy szczegółów tego przejazdu' }),
    ).toBeVisible()
  })
})
