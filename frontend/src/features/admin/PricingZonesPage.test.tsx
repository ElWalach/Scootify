import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { AdminPricing } from '../../api/admin/pricing'
import { adminPricingFixture, adminPricingFixtures } from '../../test/fixtures/admin/pricing'
import { apiError } from '../../test/fixtures/auth'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import PricingZonesPage from './PricingZonesPage'
import { expectNoAxeViolations } from '../../test/a11y'

vi.mock('react-leaflet', () => import('../../test/mockReactLeaflet'))

/** The tariffs "in the database": writes change it, so the refetch after a save shows the new state. */
let store: AdminPricing[]
/** Bodies of the write requests, in order. */
let writes: { method: string; id?: number; body: Record<string, unknown> }[]

beforeEach(() => {
  store = structuredClone(adminPricingFixtures)
  writes = []
  server.use(
    http.get('/api/admin/pricing', () => HttpResponse.json(store)),
    http.post('/api/admin/pricing', async ({ request }) => {
      const body = (await request.json()) as Record<string, unknown>
      writes.push({ method: 'POST', body })
      const created = adminPricingFixture({ ...(body as Partial<AdminPricing>), id: 42 })
      store = [...store, created]
      return HttpResponse.json(created, { status: 201 })
    }),
    http.put('/api/admin/pricing/:id', async ({ request, params }) => {
      const id = Number(params.id)
      const body = (await request.json()) as Record<string, unknown>
      writes.push({ method: 'PUT', id, body })
      const updated = { ...(body as Omit<AdminPricing, 'id'>), id }
      // One featured entry at a time, as the server does in the same transaction.
      store = store.map((entry) =>
        entry.id === id ? updated : updated.wyrozniony ? { ...entry, wyrozniony: false } : entry,
      )
      return HttpResponse.json(updated)
    }),
    http.patch('/api/admin/pricing/:id', async ({ request, params }) => {
      const id = Number(params.id)
      const { aktywny } = (await request.json()) as { aktywny: boolean }
      writes.push({ method: 'PATCH', id, body: { aktywny } })
      const entry = store.find((e) => e.id === id)
      if (!entry) return apiError(404, 'NIE_ZNALEZIONO', 'Nie znaleziono taryfy.')
      if (
        !aktywny &&
        entry.typ === 'minutowy' &&
        store.filter((e) => e.typ === 'minutowy' && e.aktywny).length === 1
      ) {
        return apiError(
          409,
          'KONFLIKT',
          'Musi zostać co najmniej jedna aktywna taryfa za minutę.',
          {
            aktywny: 'Musi zostać co najmniej jedna aktywna taryfa za minutę.',
          },
        )
      }
      store = store.map((e) => (e.id === id ? { ...e, aktywny } : e))
      return HttpResponse.json({ ...entry, aktywny })
    }),
  )
})

const card = (name: string) =>
  screen.getByRole('heading', { level: 3, name }).closest('li') as HTMLElement

const renderPage = () => renderWithProviders(<PricingZonesPage />, { route: '/admin/cennik' })

describe('PricingZonesPage – Cennik tab', () => {
  it('lists tariffs with price, type, featured badge and active switch', async () => {
    renderPage()

    await screen.findByRole('heading', { level: 3, name: 'Na minutę' })
    const minute = within(card('Na minutę'))
    expect(minute.getByText('Za minutę')).toBeInTheDocument()
    expect(minute.getByText('0,59 zł')).toBeInTheDocument()
    expect(minute.getByText('odblokowanie 2,99 zł')).toBeInTheDocument()
    expect(minute.getByRole('switch', { name: 'Taryfa „Na minutę” aktywna' })).toHaveAttribute(
      'aria-checked',
      'true',
    )

    const pack = within(card('Pakiet 60 min'))
    expect(pack.getByText('Wyróżniona')).toBeInTheDocument()
    expect(pack.getByText('60 minut · ważny 30 dni')).toBeInTheDocument()
    expect(pack.getByText('29,99 zł')).toBeInTheDocument()

    const subscription = within(card('Abonament'))
    expect(subscription.getByText('Nieaktywna')).toBeInTheDocument()
    expect(subscription.getByRole('switch')).toHaveAttribute('aria-checked', 'false')

    await expectNoAxeViolations()
  })

  it('switches a tariff off and on through PATCH and shows the new state', async () => {
    const user = userEvent.setup()
    renderPage()
    await screen.findByRole('heading', { level: 3, name: 'Abonament' })

    await user.click(screen.getByRole('switch', { name: 'Taryfa „Abonament” aktywna' }))

    await waitFor(() =>
      expect(screen.getByRole('switch', { name: 'Taryfa „Abonament” aktywna' })).toHaveAttribute(
        'aria-checked',
        'true',
      ),
    )
    expect(writes).toEqual([{ method: 'PATCH', id: 3, body: { aktywny: true } }])
  })

  it('shows the server message when the last active tariff cannot be switched off', async () => {
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('switch', { name: 'Taryfa „Na minutę” aktywna' }))

    expect(
      await screen.findByText('Musi zostać co najmniej jedna aktywna taryfa za minutę.'),
    ).toHaveAttribute('role', 'alert')
    expect(screen.getByRole('switch', { name: 'Taryfa „Na minutę” aktywna' })).toHaveAttribute(
      'aria-checked',
      'true',
    )
  })

  it('edits a tariff keeping the fields the form does not show', async () => {
    const user = userEvent.setup()
    renderPage()
    await screen.findByRole('heading', { level: 3, name: 'Pakiet 60 min' })
    await user.click(within(card('Pakiet 60 min')).getByRole('button', { name: 'Edytuj' }))
    const dialog = await screen.findByRole('dialog', { name: 'Edycja taryfy' })

    const name = within(dialog).getByLabelText('Nazwa taryfy')
    expect(name).toHaveValue('Pakiet 60 min')
    await user.clear(name)
    await user.type(name, 'Pakiet 90')
    await user.click(within(dialog).getByRole('button', { name: 'Zapisz taryfę' }))

    await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Edycja taryfy' })).toBeNull())
    expect(writes).toHaveLength(1)
    expect(writes[0]).toMatchObject({
      method: 'PUT',
      id: 2,
      body: {
        nazwa: 'Pakiet 90',
        typ: 'pakiet',
        cena: 29.99,
        minuty: 60,
        waznoscDni: 30,
        wyrozniony: true,
        // not in the form: sent back unchanged so the full update does not reset them
        aktywny: true,
        kolejnosc: 1,
      },
    })
    expect(await screen.findByRole('heading', { level: 3, name: 'Pakiet 90' })).toBeInTheDocument()
  })

  it('blocks an invalid package in the browser without a request', async () => {
    const user = userEvent.setup()
    renderPage()
    await screen.findByRole('heading', { level: 3, name: 'Pakiet 60 min' })
    await user.click(within(card('Pakiet 60 min')).getByRole('button', { name: 'Edytuj' }))
    const dialog = await screen.findByRole('dialog', { name: 'Edycja taryfy' })

    await user.clear(within(dialog).getByLabelText('Liczba minut'))
    await user.click(within(dialog).getByRole('button', { name: 'Zapisz taryfę' }))

    expect(
      await within(dialog).findByText('Podaj liczbę minut od 1 do 100 000.'),
    ).toBeInTheDocument()
    expect(writes).toHaveLength(0)
  })

  it('moves the featured badge: saving another featured tariff clears the old one', async () => {
    const user = userEvent.setup()
    renderPage()
    await screen.findByRole('heading', { level: 3, name: 'Na minutę' })
    await user.click(within(card('Na minutę')).getByRole('button', { name: 'Edytuj' }))
    const dialog = await screen.findByRole('dialog', { name: 'Edycja taryfy' })

    await user.click(within(dialog).getByRole('checkbox', { name: 'Wyróżnij taryfę' }))
    await user.click(within(dialog).getByRole('button', { name: 'Zapisz taryfę' }))

    await waitFor(() => expect(screen.getAllByText('Wyróżniona')).toHaveLength(1))
    expect(within(card('Na minutę')).getByText('Wyróżniona')).toBeInTheDocument()
    expect(within(card('Pakiet 60 min')).queryByText('Wyróżniona')).toBeNull()
  })

  it('shows a 409 on the type field when the type cannot change after a purchase', async () => {
    const user = userEvent.setup()
    server.use(
      http.put('/api/admin/pricing/:id', () =>
        apiError(409, 'KONFLIKT', 'Taryfa jest już kupiona.', {
          typ: 'Taryfę kupiono – nie można zmienić typu.',
        }),
      ),
    )
    renderPage()
    await screen.findByRole('heading', { level: 3, name: 'Na minutę' })
    await user.click(within(card('Na minutę')).getByRole('button', { name: 'Edytuj' }))
    const dialog = await screen.findByRole('dialog', { name: 'Edycja taryfy' })

    await user.selectOptions(within(dialog).getByLabelText('Typ taryfy'), 'abonament')
    await user.type(within(dialog).getByLabelText('Ważność (dni)'), '30')
    await user.click(within(dialog).getByRole('button', { name: 'Zapisz taryfę' }))

    expect(
      await within(dialog).findByText('Taryfę kupiono – nie można zmienić typu.'),
    ).toBeInTheDocument()
    expect(within(dialog).getByLabelText('Typ taryfy')).toHaveAttribute('aria-invalid', 'true')
  })

  it('creates a new tariff with a feature and adds it to the list', async () => {
    const user = userEvent.setup()
    renderPage()
    await screen.findByRole('heading', { level: 3, name: 'Abonament' })

    await user.click(screen.getByRole('button', { name: 'Dodaj taryfę' }))
    const dialog = await screen.findByRole('dialog', { name: 'Nowa taryfa' })
    await user.type(within(dialog).getByLabelText('Nazwa taryfy'), 'Pakiet 10')
    await user.selectOptions(within(dialog).getByLabelText('Typ taryfy'), 'pakiet')
    await user.type(within(dialog).getByLabelText('Cena (zł)'), '19,9')
    await user.type(within(dialog).getByLabelText('Liczba minut'), '10')
    await user.type(within(dialog).getByLabelText('Ważność (dni)'), '30')
    await user.click(within(dialog).getByRole('button', { name: 'Dodaj cechę' }))
    await user.type(within(dialog).getByLabelText('Cecha 1'), 'Bez limitu')
    await user.click(within(dialog).getByRole('button', { name: 'Zapisz taryfę' }))

    await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Nowa taryfa' })).toBeNull())
    expect(writes).toEqual([
      {
        method: 'POST',
        body: {
          nazwa: 'Pakiet 10',
          typ: 'pakiet',
          cena: 19.9,
          oplataOdblokowanie: 0,
          minuty: 10,
          waznoscDni: 30,
          opis: null,
          cechy: ['Bez limitu'],
          wyrozniony: false,
          aktywny: true,
          kolejnosc: 0,
        },
      },
    ])
    expect(await screen.findByRole('heading', { level: 3, name: 'Pakiet 10' })).toBeInTheDocument()
  })

  it('shows an empty state with an action when there are no tariffs', async () => {
    store = []
    renderPage()
    expect(await screen.findByRole('heading', { name: 'Brak taryf' })).toBeInTheDocument()
    expect(screen.getAllByRole('button', { name: 'Dodaj taryfę' })).toHaveLength(2)
  })

  it('shows an error state with a retry that loads the list again', async () => {
    const user = userEvent.setup()
    server.use(
      http.get('/api/admin/pricing', () =>
        apiError(500, 'BLAD_SERWERA', 'Coś poszło nie tak. Spróbuj ponownie.'),
      ),
    )
    renderPage()
    expect(await screen.findByRole('alert')).toHaveTextContent('Nie udało się pobrać cennika.')

    server.resetHandlers()
    server.use(http.get('/api/admin/pricing', () => HttpResponse.json(store)))
    await user.click(screen.getByRole('button', { name: 'Spróbuj ponownie' }))
    expect(await screen.findByRole('heading', { level: 3, name: 'Na minutę' })).toBeInTheDocument()
  })
})

describe('PricingZonesPage – tabs', () => {
  it('switches to the Strefy tab and back, marking the open one', async () => {
    const user = userEvent.setup()
    renderPage()
    await screen.findByRole('heading', { level: 3, name: 'Na minutę' })
    expect(screen.getByRole('tab', { name: 'Cennik' })).toHaveAttribute('aria-selected', 'true')

    await user.click(screen.getByRole('tab', { name: 'Strefy' }))
    expect(await screen.findByRole('heading', { level: 2, name: 'Strefy' })).toBeInTheDocument()
    expect(screen.getByRole('tab', { name: 'Strefy' })).toHaveAttribute('aria-selected', 'true')
    expect(screen.queryByRole('heading', { level: 3, name: 'Na minutę' })).toBeNull()

    await user.click(screen.getByRole('tab', { name: 'Cennik' }))
    expect(await screen.findByRole('heading', { level: 3, name: 'Na minutę' })).toBeInTheDocument()
  })
})
