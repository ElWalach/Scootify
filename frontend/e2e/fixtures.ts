import { expect, test } from '@playwright/test'
import type { Page } from '@playwright/test'

export { expect, test }

/** Password of every seeded dev account and of the accounts the tests register (README "Dev accounts"). */
export const PASSWORD = 'Scootify2026!'

/** Unique suffix per test, so accounts, e-mails and QR codes never collide between runs or workers. */
export function uniqueSuffix(): string {
  return `${Date.now().toString(36)}${Math.random().toString(36).slice(2, 7)}`
}

/** A fresh e-mail for a registration (`example.com` is reserved for documentation, never delivered). */
export function uniqueEmail(label: string): string {
  return `e2e-${label}-${uniqueSuffix()}@example.com`
}

/** Logs in through the login form and waits until the role's home is shown. */
export async function logIn(page: Page, login: string, home: RegExp): Promise<void> {
  await page.goto('/logowanie')
  // The form appears after the session check (`/api/auth/me`) – wait for it instead of typing into the void.
  await expect(page.getByLabel('E-mail lub login', { exact: true })).toBeVisible()
  await page.getByLabel('E-mail lub login', { exact: true }).fill(login)
  await page.getByLabel('Hasło', { exact: true }).fill(PASSWORD)
  await page.getByRole('button', { name: 'Zaloguj się', exact: true }).click()
  await expect(page).toHaveURL(home)
}

/**
 * Blocks the map's external requests (OpenStreetMap tiles, web fonts): the scenarios need only the application and
 * its API, and a slow third-party host must not hold up the page `load` event. Each spec calls it in `beforeEach`.
 */
export async function blockExternalRequests(page: Page): Promise<void> {
  await page.route(
    (url) => url.hostname !== 'localhost',
    (route) => route.abort(),
  )
}
