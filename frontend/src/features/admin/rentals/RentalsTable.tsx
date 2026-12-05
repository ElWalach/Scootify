import clsx from 'clsx'
import { ArrowDown, ArrowUp, ArrowUpDown } from 'lucide-react'
import type { Rental, RentalSort, RentalStatus } from '../../../api/admin/rentals'
import { Badge } from '../../../components/ui'
import type { BadgeTone } from '../../../components/ui'
import { formatDateTime, formatPLN } from '../../../lib/format'
import { initials, rentalDuration } from './format'

export const RENTAL_STATUS: Record<RentalStatus, { label: string; tone: BadgeTone }> = {
  aktywny: { label: 'Aktywne', tone: 'info' },
  zakonczony: { label: 'Zakończone', tone: 'success' },
  nieoplacony: { label: 'Nieopłacone', tone: 'warning' },
  anulowany: { label: 'Anulowane', tone: 'neutral' },
}

type SortField = 'rozpoczecie' | 'czas' | 'koszt'

type RentalsTableProps = {
  items: Rental[]
  /** Effective sort (the API default when the URL has none). */
  sort: RentalSort
  onSort: (field: SortField) => void
}

/** Admin rides table (design `admin-04-rentals`). Wrapped in a horizontal scroller for narrow screens. */
export function RentalsTable({ items, sort, onSort }: RentalsTableProps) {
  return (
    <div className="rounded-card border-line overflow-x-auto border bg-white">
      <table className="text-body-ui w-full min-w-[960px] text-left">
        <caption className="sr-only">Wypożyczenia</caption>
        <thead className="bg-surface text-label text-muted">
          <tr>
            <th scope="col" className="px-5 py-3 font-semibold">
              ZAMÓWIENIE
            </th>
            <th scope="col" className="px-4 py-3 font-semibold">
              KLIENT
            </th>
            <th scope="col" className="px-4 py-3 font-semibold">
              POJAZD
            </th>
            <SortHeader label="START" field="rozpoczecie" sort={sort} onSort={onSort} />
            <SortHeader label="CZAS" field="czas" sort={sort} onSort={onSort} />
            <SortHeader label="KWOTA" field="koszt" sort={sort} onSort={onSort} />
            <th scope="col" className="px-4 py-3 font-semibold">
              STATUS
            </th>
          </tr>
        </thead>
        <tbody>
          {items.map((rental) => (
            <RentalRow key={rental.id} rental={rental} />
          ))}
        </tbody>
      </table>
    </div>
  )
}

function SortHeader({
  label,
  field,
  sort,
  onSort,
}: {
  label: string
  field: SortField
  sort: RentalSort
  onSort: (field: SortField) => void
}) {
  const active = sort === field || sort === `-${field}`
  const descending = sort === `-${field}`
  const Icon = !active ? ArrowUpDown : descending ? ArrowDown : ArrowUp
  return (
    <th
      scope="col"
      aria-sort={!active ? 'none' : descending ? 'descending' : 'ascending'}
      className="px-4 py-3 font-semibold"
    >
      <button
        type="button"
        onClick={() => onSort(field)}
        className={clsx('hover:text-ink inline-flex items-center gap-1', active && 'text-ink')}
      >
        {label}
        <Icon aria-hidden size={14} />
      </button>
    </th>
  )
}

function RentalRow({ rental }: { rental: Rental }) {
  const { label, tone } = RENTAL_STATUS[rental.status]
  const inProgress = rental.status === 'aktywny'
  return (
    <tr className="border-line hover:bg-surface border-t">
      <td className="text-ui text-ink px-5 py-4 font-semibold whitespace-nowrap">{rental.numer}</td>
      <td className="px-4 py-4">
        <div className="flex items-center gap-3">
          <span
            aria-hidden
            className="bg-accent text-brand text-label flex size-8 shrink-0 items-center justify-center rounded-full font-semibold"
          >
            {initials(rental.klient.imieNazwisko)}
          </span>
          <span className="text-ink">{rental.klient.imieNazwisko}</span>
        </div>
      </td>
      <td className="text-ink px-4 py-4 whitespace-nowrap">{rental.hulajnoga.kodQr}</td>
      <td className="text-ink px-4 py-4 whitespace-nowrap">
        <time dateTime={rental.rozpoczecie}>{formatDateTime(rental.rozpoczecie)}</time>
      </td>
      <td className="text-ink px-4 py-4 whitespace-nowrap">
        {inProgress ? 'w toku' : rentalDuration(rental.czasSek)}
      </td>
      <td className="text-ink px-4 py-4 whitespace-nowrap">
        {inProgress ? '—' : formatPLN(rental.koszt)}
      </td>
      <td className="px-4 py-4">
        <Badge tone={tone}>{label}</Badge>
      </td>
    </tr>
  )
}
