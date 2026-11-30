import clsx from 'clsx'
import { ArrowDownToLine, Package, TriangleAlert, Zap } from 'lucide-react'
import type { LucideIcon } from 'lucide-react'
import { useTransactions } from '../../../api/account'
import type { Transaction, TransactionType } from '../../../api/types'
import { Button, EmptyState, ErrorState, Spinner } from '../../../components/ui'
import { formatSigned, formatTransactionDate } from './utils'

const ICONS: Record<TransactionType, LucideIcon> = {
  doladowanie: ArrowDownToLine,
  przejazd: Zap,
  pakiet: Package,
  kara: TriangleAlert,
}

const FALLBACK_TITLE: Record<TransactionType, string> = {
  doladowanie: 'Doładowanie',
  przejazd: 'Przejazd',
  pakiet: 'Pakiet',
  kara: 'Kara',
}

function Row({ tx }: { tx: Transaction }) {
  const Icon = ICONS[tx.typ]
  return (
    <li className="flex items-center gap-3 px-4 py-3">
      <span
        aria-hidden
        className={clsx(
          'flex size-9 shrink-0 items-center justify-center rounded-full',
          tx.typ === 'kara' ? 'bg-danger-bg text-danger-fg' : 'bg-surface text-brand',
        )}
      >
        <Icon size={18} />
      </span>
      <div className="min-w-0 flex-1">
        <p className="text-ui text-ink truncate">{tx.opis ?? FALLBACK_TITLE[tx.typ]}</p>
        <p className="text-label text-muted">{formatTransactionDate(tx.utworzono)}</p>
      </div>
      <p
        className={clsx(
          'text-ui shrink-0 whitespace-nowrap',
          tx.kwota > 0 ? 'text-success-fg' : 'text-ink',
        )}
      >
        {formatSigned(tx.kwota)}
      </p>
    </li>
  )
}

/** Paged wallet ledger ("Ostatnie transakcje"). */
export function TransactionList() {
  const { data, isPending, isError, refetch, hasNextPage, fetchNextPage, isFetchingNextPage } =
    useTransactions()

  if (isPending) {
    return (
      <div className="flex justify-center py-8">
        <Spinner size={28} />
      </div>
    )
  }
  if (isError) return <ErrorState message="Nie udało się pobrać transakcji." onRetry={refetch} />

  const items = data.pages.flatMap((p) => p.elementy)
  if (items.length === 0) {
    return (
      <EmptyState
        title="Brak transakcji"
        description="Doładowania, przejazdy i zakupy pakietów pojawią się tutaj."
      />
    )
  }

  return (
    <div className="flex flex-col gap-3">
      <ul className="rounded-card border-line divide-line divide-y border bg-white">
        {items.map((tx) => (
          <Row key={tx.id} tx={tx} />
        ))}
      </ul>
      {hasNextPage && (
        <Button variant="outline" onClick={() => fetchNextPage()} loading={isFetchingNextPage}>
          Pokaż starsze
        </Button>
      )}
    </div>
  )
}
