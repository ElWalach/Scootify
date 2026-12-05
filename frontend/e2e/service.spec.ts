import { blockExternalRequests, expect, logIn, test } from './fixtures'

test.describe('service technician', () => {
  test.beforeEach(async ({ page }) => blockExternalRequests(page))

  test('sees the task list and swaps a battery via the manual code (no camera)', async ({
    page,
    request,
  }) => {
    await logIn(page, 'serwis', /\/serwis\/?$/)

    // Phone: a list of cards; desktop (lg): a table with the same name. Both carry "Rozpocznij: …" per open task.
    await page.goto('/serwis/zadania')
    const tasks = page
      .getByRole('list', { name: 'Lista zadań' })
      .or(page.getByRole('table', { name: 'Lista zadań' }))
    await expect(tasks).toBeVisible()
    await expect(page.getByRole('button', { name: /^Rozpocznij: / }).first()).toBeVisible()

    // A scooter that needs a battery: `GET /api/scooters?status=do_naladowania` (public).
    const response = await request.get('/api/scooters', {
      params: { status: 'do_naladowania', liczba: '1' },
    })
    expect(response.ok()).toBeTruthy()
    const { elementy } = (await response.json()) as { elementy: { kodQr: string }[] }
    expect(elementy, 'seed should contain a scooter with status do_naladowania').not.toHaveLength(0)
    const code = elementy[0].kodQr

    // Headless Chromium has no camera: the scanner falls back to the typed code ("Wpisz ID ręcznie").
    // On desktop the typed code is always open (no toggle), on phone it is opened first.
    await page.goto('/serwis/skanuj')
    const desktop = (page.viewportSize()?.width ?? 0) >= 1024
    if (!desktop) await page.getByRole('button', { name: 'Wpisz ID ręcznie', exact: true }).click()
    await page.getByLabel('ID hulajnogi (kod QR)', { exact: true }).fill(code)
    await page.getByRole('button', { name: 'Szukaj', exact: true }).click()
    await expect(page.getByRole('heading', { name: `Wykryto: ${code}` })).toBeVisible()

    await page.getByRole('button', { name: 'Wymień baterię', exact: true }).click()
    await page
      .getByRole('dialog', { name: 'Wymienić baterię?' })
      .getByRole('button', { name: 'Potwierdź', exact: true })
      .click()
    await expect(
      page.getByRole('status').filter({ hasText: 'Bateria wymieniona na 100%' }),
    ).toBeVisible()
  })
})
