import { useSyncExternalStore } from 'react'

/** Same breakpoint as Tailwind's `lg` (1024 px): the desktop/tablet service layout starts here. */
export const DESKTOP_QUERY = '(min-width: 1024px)'

function getMatches(): boolean {
  return typeof window.matchMedia === 'function' && window.matchMedia(DESKTOP_QUERY).matches
}

function subscribe(onChange: () => void): () => void {
  if (typeof window.matchMedia !== 'function') return () => undefined
  const query = window.matchMedia(DESKTOP_QUERY)
  query.addEventListener('change', onChange)
  return () => query.removeEventListener('change', onChange)
}

/**
 * `true` from the `lg` breakpoint. Used only where the structure differs between phone and desktop (Tailwind
 * `lg:` classes cover the rest). Without `matchMedia` (jsdom, old browsers) it is `false`, i.e. the phone layout.
 */
export function useIsDesktop(): boolean {
  return useSyncExternalStore(subscribe, getMatches, () => false)
}
