import { act, renderHook } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { mockViewport } from '../test/matchMedia'
import { LG_QUERY, MD_QUERY, useMediaQuery } from './useMediaQuery'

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
})
