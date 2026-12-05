import { PASSWORD, blockExternalRequests, expect, test, uniqueEmail } from './fixtures'

/** Quick top-up of the default amount in the wallet (`TopUp`). */
const TOP_UP_PLN = 50

/** "46,42 zł" → 46.42 (the balance is formatted pl-PL). */
const parsePLN = (text: string) => Number(text.replace(/[^\d,]/g, '').replace(',', '.'))

test.describe('new client', () => {
  test.beforeEach(async ({ page }) => blockExternalRequests(page))

  test('registers, tops up 50 zł, unlocks the nearest scooter, ends the ride and sees it in history with a lower balance', async ({
    page,
  }) => {
    // 1. Register – the form is shown only after the session check, so wait for it before typing.
    await page.goto('/rejestracja')
    await expect(page.getByLabel('Imię i nazwisko', { exact: true })).toBeVisible()
    await page.getByLabel('Imię i nazwisko', { exact: true }).fill('Ewa Testowa')
    await page.getByLabel('E-mail', { exact: true }).fill(uniqueEmail('klient'))
    await page.getByLabel('Telefon', { exact: true }).fill('+48 600 200 300')
    await page.getByLabel('Hasło', { exact: true }).fill(PASSWORD)
    await page.getByLabel('Powtórz hasło', { exact: true }).fill(PASSWORD)
    await page.getByLabel(/Akceptuję/).check()
    await page.getByRole('button', { name: 'Utwórz konto', exact: true }).click()
    await expect(page).toHaveURL(/\/app\/?$/)

    // 2. Top up 50 zł (the default amount) through the confirmation dialog.
    await page.goto('/app/portfel')
    await expect(page.getByTestId('balance')).toHaveText(/0,00\s*zł/)
    await page.getByRole('button', { name: /^Doładuj 50\s*zł$/ }).click()
    const topUpDialog = page.getByRole('dialog', { name: 'Potwierdź doładowanie' })
    await topUpDialog.getByRole('button', { name: 'Potwierdź', exact: true }).click()
    await expect(page.getByTestId('balance')).toHaveText(new RegExp(`${TOP_UP_PLN},00\\s*zł`))

    // 3. Unlock the nearest scooter: nearby list → details → unlock page → unlock.
    await page.goto('/app')
    const nearest = page.getByRole('button', { name: /^\S+\s+\d+%/ }).first()
    await expect(nearest).toBeVisible()
    await nearest.click()
    await page.getByRole('link', { name: 'Odblokuj hulajnogę', exact: true }).click()
    await expect(page).toHaveURL(/\/app\/odblokuj\/\d+$/)
    await page.getByRole('button', { name: 'Odblokuj hulajnogę', exact: true }).click()
    await expect(page).toHaveURL(/\/app\/przejazd$/)
    await expect(page.getByText('Przejazd w toku', { exact: true })).toBeVisible()

    // 4. End the ride and confirm in the dialog.
    await page.getByRole('button', { name: 'Zakończ przejazd', exact: true }).click()
    const endDialog = page.getByRole('dialog', { name: 'Zakończyć przejazd?' })
    await endDialog.getByRole('button', { name: 'Zakończ przejazd', exact: true }).click()
    await expect(page).toHaveURL(/\/app\/przejazd\/\d+\/podsumowanie$/)
    await expect(page.getByRole('heading', { name: 'Podsumowanie przejazdu' })).toBeVisible()

    // 5. History shows the ride, the wallet balance went down (unlock fee + ride time).
    await page.goto('/app/przejazdy')
    await expect(page.getByTestId('stat-liczba')).toHaveText('1')
    await expect(page.getByRole('listitem').filter({ has: page.locator('time') })).toHaveCount(1)

    await page.goto('/app/portfel')
    await expect(page.getByTestId('balance')).toHaveText(/\d+,\d{2}\s*zł/)
    await expect
      .poll(async () => parsePLN((await page.getByTestId('balance').textContent()) ?? ''))
      .toBeLessThan(TOP_UP_PLN)
  })
})
