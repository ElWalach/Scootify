import { useEffect, useState } from 'react'

/** Tailwind `md` and `lg` breakpoints as media queries (keep in sync with the Tailwind screens). */
export const MD_QUERY = '(min-width: 768px)'
export const LG_QUERY = '(min-width: 1024px)'

function canMatch(): boolean {
  return typeof window !== 'undefined' && typeof window.matchMedia === 'function'
}

/**
 * Calls `onChange` when the query's match state changes and returns the unsubscribe function. Uses
 * `addEventListener` where it exists, the legacy `addListener` otherwise (Safari < 14), and does nothing when neither
 * is available. Never throws, so a `matchMedia` stub or old browser falls back to the initial value.
 */
export function subscribeToMediaQuery(list: MediaQueryList, onChange: () => void): () => void {
  if (typeof list.addEventListener === 'function') {
    list.addEventListener('change', onChange)
    return () => {
      if (typeof list.removeEventListener === 'function')
        list.removeEventListener('change', onChange)
    }
  }
  if (typeof list.addListener === 'function') {
    list.addListener(onChange)
    return () => {
      if (typeof list.removeListener === 'function') list.removeListener(onChange)
    }
  }
  return () => undefined
}

/**
 * `true` while `query` matches the viewport. Without `window.matchMedia` (old browsers, jsdom) it returns `false`,
 * which is the mobile layout. Use it only where the structure must differ (bottom sheet vs side panel); plain
 * responsive styling belongs to Tailwind `md:`/`lg:` classes.
 */
export function useMediaQuery(query: string): boolean {
  const [matches, setMatches] = useState(() => canMatch() && window.matchMedia(query).matches)

  useEffect(() => {
    if (!canMatch()) return
    const list = window.matchMedia(query)
    const sync = () => setMatches(list.matches)
    sync()
    return subscribeToMediaQuery(list, sync)
  }, [query])

  return matches
}
