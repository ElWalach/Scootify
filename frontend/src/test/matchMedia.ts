import { afterEach, vi } from 'vitest'

type Listener = () => void

/**
 * Pretends the viewport is `width` px wide (jsdom has no `matchMedia`). Evaluates `(min-width: Npx)` and
 * `(max-width: Npx)` queries, the only ones the app uses. `resize` moves the viewport and notifies `change`
 * listeners. Stubs are removed after each test.
 */
export function mockViewport(width: number) {
  let current = width
  const listeners = new Map<string, Set<Listener>>()

  const evaluate = (query: string): boolean => {
    const min = /min-width:\s*(\d+)px/.exec(query)
    const max = /max-width:\s*(\d+)px/.exec(query)
    return (!min || current >= Number(min[1])) && (!max || current <= Number(max[1]))
  }

  const matchMedia = vi.fn(
    (query: string): MediaQueryList =>
      ({
        get matches() {
          return evaluate(query)
        },
        media: query,
        onchange: null,
        addEventListener: (_type: string, listener: Listener) => {
          const set = listeners.get(query) ?? new Set<Listener>()
          set.add(listener)
          listeners.set(query, set)
        },
        removeEventListener: (_type: string, listener: Listener) => {
          listeners.get(query)?.delete(listener)
        },
        addListener: () => undefined,
        removeListener: () => undefined,
        dispatchEvent: () => false,
      }) as unknown as MediaQueryList,
  )

  vi.stubGlobal('matchMedia', matchMedia)

  return {
    resize(next: number) {
      current = next
      for (const set of listeners.values()) [...set].forEach((listener) => listener())
    },
  }
}

afterEach(() => {
  vi.unstubAllGlobals()
})
