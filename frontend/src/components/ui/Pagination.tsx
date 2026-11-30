import clsx from 'clsx'
import { ChevronLeft, ChevronRight } from 'lucide-react'

type PaginationProps = { page: number; pageCount: number; onPageChange: (page: number) => void }

/** Page numbers to show: first, last, and a window of one around the current page; `null` = ellipsis. */
export function pageWindow(page: number, pageCount: number): (number | null)[] {
  const wanted = new Set(
    [1, pageCount, page - 1, page, page + 1].filter((p) => p >= 1 && p <= pageCount),
  )
  const sorted = [...wanted].sort((a, b) => a - b)
  return sorted.flatMap((p, i) => (i > 0 && p - sorted[i - 1] > 1 ? [null, p] : [p]))
}

const ITEM =
  'text-body-ui rounded-btn flex size-9 items-center justify-center font-medium disabled:text-muted disabled:cursor-not-allowed'

export function Pagination({ page, pageCount, onPageChange }: PaginationProps) {
  if (pageCount <= 1) return null
  return (
    <nav aria-label="Paginacja">
      <ul className="flex items-center gap-1">
        <li>
          <button
            type="button"
            aria-label="Poprzednia strona"
            disabled={page <= 1}
            onClick={() => onPageChange(page - 1)}
            className={clsx(ITEM, 'hover:bg-surface')}
          >
            <ChevronLeft aria-hidden size={18} />
          </button>
        </li>
        {pageWindow(page, pageCount).map((p, i) => (
          <li key={p ?? `gap-${i}`}>
            {p === null ? (
              <span aria-hidden className={clsx(ITEM, 'text-muted')}>
                …
              </span>
            ) : (
              <button
                type="button"
                aria-label={`Strona ${p}`}
                aria-current={p === page ? 'page' : undefined}
                onClick={() => onPageChange(p)}
                className={clsx(
                  ITEM,
                  p === page ? 'bg-brand text-white' : 'text-ink hover:bg-surface',
                )}
              >
                {p}
              </button>
            )}
          </li>
        ))}
        <li>
          <button
            type="button"
            aria-label="Następna strona"
            disabled={page >= pageCount}
            onClick={() => onPageChange(page + 1)}
            className={clsx(ITEM, 'hover:bg-surface')}
          >
            <ChevronRight aria-hidden size={18} />
          </button>
        </li>
      </ul>
    </nav>
  )
}
