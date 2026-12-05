import { configureAxe } from 'vitest-axe'
import type { AxeCore } from 'vitest-axe'
import { expect } from 'vitest'

/**
 * axe-core configured for jsdom. Rules that cannot be judged here are disabled, with the reason:
 * - `color-contrast`: jsdom computes no layout, colours or backgrounds, so every ratio would be a false result.
 *   Contrast is checked against the tokens in `docs/design/tokens.md` (WCAG AA, see `styles/tokens.test.tsx`).
 * - `region`: page tests render one screen without its app shell. Every layout wraps its `Outlet` in `<main>`
 *   (and renders its own `<nav>`/`<header>`), so content is inside landmarks in the real app.
 */
const axe = configureAxe({
  rules: {
    'color-contrast': { enabled: false },
    region: { enabled: false },
  },
})

/** One readable line per violation, so a failing test names the rule, the element and the fix. */
function describeViolations(violations: AxeCore.Result[]): string[] {
  return violations.map(
    (violation) =>
      `${violation.id} (${violation.impact ?? 'n/a'}): ${violation.help} → ${violation.nodes
        .map((node) => node.target.join(' '))
        .join(', ')}`,
  )
}

/**
 * Runs axe over `container` (default: the whole document) and fails with the list of violations.
 * Call it in page tests on the main rendered state, after the async data has been shown.
 */
export async function expectNoAxeViolations(container: Element = document.body) {
  const results = await axe(container)
  expect(describeViolations(results.violations)).toEqual([])
}
