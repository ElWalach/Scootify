import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { QueryClient } from '@tanstack/react-query'
import { meKey } from './auth'
import { apiFetch } from './client'
import type { BuyPackageResponse, Page, Transaction, Wallet } from './types'

/**
 * Hooks for `/api/me/*` (docs/api.md "My account"), one section per area: Wallet, then (added by later tickets)
 * ride history, profile. Keys deliberately do NOT start with `'me'`: that prefix belongs to the session user
 * (`meKey`) and invalidating it must not refetch everything, while logout drops every other key.
 */
export const accountKeys = {
  wallet: ['wallet'] as const,
  transactions: ['transactions'] as const,
}

// ── Wallet ──

const TRANSACTIONS_PAGE_SIZE = 20

/** After any balance change: the `me` user (saldo), the wallet and the ledger are stale. */
function invalidateWallet(queryClient: QueryClient) {
  return Promise.all([
    queryClient.invalidateQueries({ queryKey: meKey }),
    queryClient.invalidateQueries({ queryKey: accountKeys.wallet }),
    queryClient.invalidateQueries({ queryKey: accountKeys.transactions }),
  ])
}

/** `GET /api/me/wallet` – balance, active package and the (fictional) payment card. */
export function useWallet() {
  return useQuery({
    queryKey: accountKeys.wallet,
    queryFn: ({ signal }) => apiFetch<Wallet>('/me/wallet', { signal }),
  })
}

/** `POST /api/me/wallet/topup` `{ kwota }` → `{ saldo }`. Errors: 400 WALIDACJA (`pola.kwota`). */
export function useTopUp() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (kwota: number) =>
      apiFetch<{ saldo: number }>('/me/wallet/topup', { method: 'POST', body: { kwota } }),
    onSuccess: () => invalidateWallet(queryClient),
  })
}

/** `POST /api/me/wallet/packages` `{ cennikId }`. Errors: 400, 404, 409 BRAK_SRODKOW. */
export function useBuyPackage() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (cennikId: number) =>
      apiFetch<BuyPackageResponse>('/me/wallet/packages', { method: 'POST', body: { cennikId } }),
    onSuccess: () => invalidateWallet(queryClient),
  })
}

/** `GET /api/me/transactions` – newest first; call `fetchNextPage` for older ones. */
export function useTransactions() {
  return useInfiniteQuery({
    queryKey: accountKeys.transactions,
    initialPageParam: 1,
    queryFn: ({ pageParam, signal }) =>
      apiFetch<Page<Transaction>>('/me/transactions', {
        query: { strona: pageParam, liczba: TRANSACTIONS_PAGE_SIZE },
        signal,
      }),
    getNextPageParam: (last) =>
      last.strona * last.liczba < last.razem ? last.strona + 1 : undefined,
  })
}
