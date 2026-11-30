import type { Rola } from '../../api/types'

/** Landing page of each role. */
export const HOME_BY_ROLE: Record<Rola, string> = {
  klient: '/app',
  serwisant: '/serwis',
  administrator: '/admin',
}

/** Area prefixes each role may open (admin may also use the service area). */
const AREAS_BY_ROLE: Record<Rola, string[]> = {
  klient: ['/app'],
  serwisant: ['/serwis'],
  administrator: ['/admin', '/serwis'],
}

const AUTH_PAGES = ['/logowanie', '/rejestracja']

const inArea = (path: string, area: string) => path === area || path.startsWith(`${area}/`)

/**
 * Where to send a freshly logged-in user: `next` when it is a same-site path the role may open
 * (own area, or a public page other than the auth screens), otherwise the role's home.
 * Rejects absolute / protocol-relative URLs so `?next=` can't become an open redirect.
 */
export function resolveRedirect(rola: Rola, next: string | null): string {
  if (!next || !next.startsWith('/') || next.startsWith('//') || next.includes('\\')) {
    return HOME_BY_ROLE[rola]
  }
  const path = next.split(/[?#]/)[0]
  if (AUTH_PAGES.includes(path)) return HOME_BY_ROLE[rola]
  const isGuardedArea = ['/app', '/serwis', '/admin'].some((area) => inArea(path, area))
  if (!isGuardedArea) return next
  return AREAS_BY_ROLE[rola].some((area) => inArea(path, area)) ? next : HOME_BY_ROLE[rola]
}
