import { vi } from 'vitest'
import { DESKTOP_QUERY } from '../features/service/useIsDesktop'

/**
 * Pretends the viewport is at least `lg` (desktop) or phone/tablet-portrait width. Only `DESKTOP_QUERY` answers
 * `true`. Call `vi.unstubAllGlobals()` in `afterEach` of the test that stubs it.
 */
export function stubViewport(desktop: boolean) {
  vi.stubGlobal('matchMedia', (query: string) => ({
    matches: desktop && query === DESKTOP_QUERY,
    media: query,
    onchange: null,
    addEventListener: vi.fn(),
    removeEventListener: vi.fn(),
    addListener: vi.fn(),
    removeListener: vi.fn(),
    dispatchEvent: vi.fn(),
  }))
}
