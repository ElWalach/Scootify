import { act, renderHook } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { DESKTOP_QUERY, useIsDesktop } from './useIsDesktop'

afterEach(() => vi.unstubAllGlobals())

describe('useIsDesktop', () => {
  it('uses the lg breakpoint', () => {
    expect(DESKTOP_QUERY).toBe('(min-width: 1024px)')
  })

  it('falls back to the phone layout when matchMedia is missing (jsdom)', () => {
    vi.stubGlobal('matchMedia', undefined)

    const { result } = renderHook(() => useIsDesktop())

    expect(result.current).toBe(false)
  })

  it('reports the breakpoint and re-renders when the viewport crosses it', () => {
    let desktop = false
    let notify: (() => void) | undefined
    vi.stubGlobal('matchMedia', (query: string) => ({
      get matches() {
        return desktop && query === DESKTOP_QUERY
      },
      media: query,
      addEventListener: (_type: string, listener: () => void) => {
        notify = listener
      },
      removeEventListener: vi.fn(),
    }))

    const { result } = renderHook(() => useIsDesktop())
    expect(result.current).toBe(false)

    act(() => {
      desktop = true
      notify?.()
    })
    expect(result.current).toBe(true)
  })
})
