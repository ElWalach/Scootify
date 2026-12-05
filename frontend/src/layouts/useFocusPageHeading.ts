import { useEffect, useRef } from 'react'
import { useLocation } from 'react-router-dom'

/** How long a lazily loaded page may take to render its `h1` before focus is given up. */
const WAIT_FOR_HEADING_MS = 3000

/**
 * After a route change (not on the first render, not on query-only changes) moves keyboard and screen-reader
 * focus to the page `h1`, so the new screen is announced instead of focus staying on the link that was used.
 * Attach the returned ref to the layout's `<main>`. Lazy pages render their heading later, so the observer waits
 * for it (up to `WAIT_FOR_HEADING_MS`).
 */
export function useFocusPageHeading<T extends HTMLElement>() {
  const { pathname } = useLocation()
  const ref = useRef<T>(null)
  const lastPathname = useRef(pathname)

  useEffect(() => {
    if (lastPathname.current === pathname) return
    lastPathname.current = pathname

    const main = ref.current
    if (!main) return

    const focusHeading = () => {
      const heading = main.querySelector('h1')
      if (!heading) return false
      heading.setAttribute('tabindex', '-1')
      heading.focus()
      return true
    }
    if (focusHeading()) return

    const observer = new MutationObserver(() => {
      if (focusHeading()) observer.disconnect()
    })
    observer.observe(main, { childList: true, subtree: true })
    const timer = setTimeout(() => observer.disconnect(), WAIT_FOR_HEADING_MS)
    return () => {
      observer.disconnect()
      clearTimeout(timer)
    }
  }, [pathname])

  return ref
}
