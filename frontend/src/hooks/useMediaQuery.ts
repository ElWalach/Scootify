import { useEffect, useState } from 'react'

/** Tailwind `md` and `lg` breakpoints as media queries (keep in sync with the Tailwind screens). */
export const MD_QUERY = '(min-width: 768px)'
export const LG_QUERY = '(min-width: 1024px)'

function canMatch(): boolean {
  return typeof window !== 'undefined' && typeof window.matchMedia === 'function'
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
    list.addEventListener('change', sync)
    return () => list.removeEventListener('change', sync)
  }, [query])

  return matches
}
