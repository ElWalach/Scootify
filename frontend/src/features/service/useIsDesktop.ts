import { LG_QUERY, useMediaQuery } from '../../hooks/useMediaQuery'

/** Same breakpoint as Tailwind's `lg` (1024 px): the desktop/tablet service layout starts here. */
export const DESKTOP_QUERY = LG_QUERY

/**
 * `true` from the `lg` breakpoint. Used only where the structure differs between phone and desktop (Tailwind
 * `lg:` classes cover the rest). Without `matchMedia` (jsdom, old browsers) it is `false`, i.e. the phone layout.
 * One implementation: `hooks/useMediaQuery`.
 */
export function useIsDesktop(): boolean {
  return useMediaQuery(DESKTOP_QUERY)
}
