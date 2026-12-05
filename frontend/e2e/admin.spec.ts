import { blockExternalRequests, expect, logIn, test, uniqueSuffix } from './fixtures'

test.describe('administrator', () => {
  test.beforeEach(async ({ page }) => blockExternalRequests(page))

  test('sees the dashboard KPIs and a newly added scooter in the fleet list', async ({ page }) => {
    await logIn(page, 'admin', /\/admin\/?$/)

    // Dashboard KPI tiles (labels from `KpiTiles`, values from `GET /api/admin/dashboard`).
    for (const label of ['W użyciu', 'Dostępne', 'W serwisie', 'Do naładowania', 'Przychód dziś']) {
      await expect(page.getByText(label, { exact: true }).first()).toBeVisible()
    }

    // Add a scooter with a unique QR code (the form validates `kodQr` against `[A-Za-z0-9_-]{1,32}`).
    const code = `E2E-${uniqueSuffix()}`
    await page.goto('/admin/flota/nowa')
    await expect(page.getByLabel('ID pojazdu (kod QR)', { exact: true })).toBeVisible()
    await page.getByLabel('ID pojazdu (kod QR)', { exact: true }).fill(code)
    await page.getByLabel('Model', { exact: true }).selectOption({ index: 1 })
    await page.getByLabel('Numer seryjny', { exact: true }).fill(`SN-${code}`)
    await page.getByLabel('Strefa', { exact: true }).selectOption({ index: 1 })
    await page.getByRole('button', { name: 'Dodaj hulajnogę', exact: true }).click()
    await expect(page).toHaveURL(/\/admin\/flota\/\d+$/)
    await expect(
      page.getByRole('status').filter({ hasText: `Dodano hulajnogę ${code}.` }),
    ).toBeVisible()

    // The new scooter is in the fleet list (searched by its code to keep the list short).
    await page.goto(`/admin/flota?q=${code}`)
    await expect(page.getByText(code, { exact: true })).toBeVisible()
  })
})
