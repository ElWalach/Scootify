import { act, renderHook } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { mockViewport } from '../test/matchMedia'
import { LG_QUERY, MD_QUERY, subscribeToMediaQuery, useMediaQuery } from './useMediaQuery'

/** A `MediaQueryList` with only the given listener API (`matches` is live through `width`). */
function legacyMatchMedia(listenerApi: 'legacy' | 'none', width: () => number) {
  const listeners = new Set<() => void>()
  const list = {
    get matches() {
      return width() >= 1024
    },
    media: LG_QUERY,
    ...(listenerApi === 'legacy'
      ? {
          addListener: (listener: () => void) => listeners.add(listener),
          removeListener: (listener: () => void) => listeners.delete(listener),
        }
      : {}),
  }
  vi.stubGlobal('matchMedia', () => list)
  return { notify: () => listeners.forEach((listener) => listener()), listeners }
}

describe('useMediaQuery', () => {
  it('is false when matchMedia is unavailable (mobile layout)', () => {
    vi.stubGlobal('matchMedia', undefined)
    const { result } = renderHook(() => useMediaQuery(LG_QUERY))
    expect(result.current).toBe(false)
  })

  it.each([
    [390, false, false],
    [800, true, false],
    [1440, true, true],
  ])('at %ipx: md %s, lg %s', (width, md, lg) => {
    mockViewport(width)
    const { result } = renderHook(() => ({
      md: useMediaQuery(MD_QUERY),
      lg: useMediaQuery(LG_QUERY),
    }))
    expect(result.current).toEqual({ md, lg })
  })

  it('follows the viewport when it is resized', () => {
    const viewport = mockViewport(390)
    const { result } = renderHook(() => useMediaQuery(LG_QUERY))
    expect(result.current).toBe(false)

    act(() => viewport.resize(1280))
    expect(result.current).toBe(true)

    act(() => viewport.resize(600))
    expect(result.current).toBe(false)
  })

  it('falls back to the legacy addListener/removeListener API (Safari < 14)', () => {
    let width = 390
    const { notify, listeners } = legacyMatchMedia('legacy', () => width)

    const { result, unmount } = renderHook(() => useMediaQuery(LG_QUERY))
    expect(result.current).toBe(false)
    expect(listeners.size).toBe(1)

    width = 1280
    act(() => notify())
    expect(result.current).toBe(true)

    unmount()
    expect(listeners.size).toBe(0)
  })

  it('does not throw and keeps the initial value when no listener API exists', () => {
    const width = 1280
    legacyMatchMedia('none', () => width)

    const { result, unmount } = renderHook(() => useMediaQuery(LG_QUERY))
    expect(result.current).toBe(true)

    expect(() => unmount()).not.toThrow()
  })

  it('subscribeToMediaQuery returns a no-op unsubscribe when nothing can listen', () => {
    const list = { matches: true, media: LG_QUERY } as unknown as MediaQueryList
    const unsubscribe = subscribeToMediaQuery(list, () => undefined)
    expect(() => unsubscribe()).not.toThrow()
  })
})
