import { describe, expect, it } from 'vitest'
import { ApiError } from '../api/client'
import { createQueryClient, shouldRetry } from './queryClient'

describe('query client defaults', () => {
  it('retries once for server and network errors', () => {
    const error = new ApiError(500, 'BLAD_SERWERA', 'x')
    expect(shouldRetry(0, error)).toBe(true)
    expect(shouldRetry(1, error)).toBe(false)
    expect(shouldRetry(0, new Error('network'))).toBe(true)
  })

  it('never retries 4xx errors', () => {
    expect(shouldRetry(0, new ApiError(404, 'NIE_ZNALEZIONO', 'x'))).toBe(false)
    expect(shouldRetry(0, new ApiError(401, 'NIEZALOGOWANY', 'x'))).toBe(false)
  })

  it('disables refetch on window focus', () => {
    const options = createQueryClient().getDefaultOptions().queries
    expect(options?.refetchOnWindowFocus).toBe(false)
    expect(options?.retry).toBe(shouldRetry)
  })
})
