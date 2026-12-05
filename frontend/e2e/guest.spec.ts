import { blockExternalRequests, expect, test } from './fixtures'

test.describe('guest', () => {
  test.beforeEach(async ({ page }) => blockExternalRequests(page))

  test('shows pricing from the API, map pins and the login prompt on a pin', async ({ page }) => {
    await page.goto('/')
    // Pricing comes from `GET /api/pricing` (seeded), not from the page source.
    await expect(page.getByRole('heading', { name: 'Na minutę', exact: true })).toBeVisible()
    await expect(page.getByRole('heading', { name: 'Pakiet 60 min', exact: true })).toBeVisible()

    await page.goto('/mapa')
    await expect(page.getByText(/Dostępne teraz: [1-9]\d*/)).toBeVisible()
    const pin = page.getByRole('button', { name: 'Hulajnoga dostępna' }).first()
    await expect(pin).toBeVisible()

    // Pins overlap at this zoom and the sticky header covers the top of the page, so a coordinate click would hit
    // a neighbouring pin or the header. Leaflet listens for the DOM click on the marker: dispatch it on the pin.
    await pin.dispatchEvent('click')

    await expect(
      page.getByRole('heading', { name: 'Zaloguj się, aby wypożyczyć', exact: true }),
    ).toBeVisible()
    await expect(page.getByRole('link', { name: 'Załóż konto', exact: true }).last()).toBeVisible()
  })
})
