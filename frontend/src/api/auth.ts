import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { QueryClient } from '@tanstack/react-query'
import { ApiError, apiFetch } from './client'
import type { LoginRequest, RegisterRequest, User } from './types'

export const meKey = ['me'] as const

/**
 * `GET /api/auth/me` – the logged-in user, or `null` for anonymous visitors (401).
 * Other failures (network, blocked account 403) stay errors. Never retried.
 */
export function useMe() {
  return useQuery({
    queryKey: meKey,
    queryFn: async ({ signal }): Promise<User | null> => {
      try {
        return await apiFetch<User>('/auth/me', { signal })
      } catch (error) {
        if (error instanceof ApiError && error.status === 401) return null
        throw error
      }
    },
    retry: false,
    staleTime: 60_000,
  })
}

/** `POST /api/auth/login` → `User` (also seeds the `me` cache). Errors: 400, 401, 403, 429. */
export function useLogin() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: LoginRequest) => apiFetch<User>('/auth/login', { method: 'POST', body }),
    onSuccess: (user) => queryClient.setQueryData(meKey, user),
  })
}

/** `POST /api/auth/register` → `User`, already logged in. Errors: 400 (`pola`), 409 (`pola.email`). */
export function useRegister() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: RegisterRequest) =>
      apiFetch<User>('/auth/register', { method: 'POST', body }),
    onSuccess: (user) => queryClient.setQueryData(meKey, user),
  })
}

/** Forget the session locally: `me` becomes anonymous and all user-specific data is dropped. */
function clearSession(queryClient: QueryClient) {
  queryClient.removeQueries({ predicate: (query) => query.queryKey[0] !== meKey[0] })
  queryClient.setQueryData(meKey, null)
}

/** `POST /api/auth/logout` (204). Clears cached user data even if the request fails. */
export function useLogout() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: () => apiFetch<void>('/auth/logout', { method: 'POST' }),
    onSettled: () => clearSession(queryClient),
  })
}
