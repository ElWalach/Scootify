import { Receipt, Search } from 'lucide-react'
import { useState } from 'react'
import type { FormEvent } from 'react'
import { useSearchParams } from 'react-router-dom'
import { rentalsCsvUrl, useAdminRentals } from '../../api/admin/rentals'
import {
  Button,
  Chip,
  EmptyState,
  ErrorState,
  Field,
  Pagination,
  Spinner,
} from '../../components/ui'
import {
  DEFAULT_SORT,
  PAGE_SIZE,
  STATUS_FILTERS,
  isRangeInverted,
  nextSort,
  parseRentalFilters,
  toRentalSearchParams,
} from './rentals/filters'
import type { RentalFilters } from './rentals/filters'
import { zamowienia } from './rentals/format'
import { RentalsTable } from './rentals/RentalsTable'

const COUNT = new Intl.NumberFormat('pl-PL', { useGrouping: 'always' })

/**
 * `/admin/wypozyczenia` – all rides of all users (spec A-1). Filters, sort and page live in the URL,
 * so a filtered view can be bookmarked or shared; the CSV link carries the same filters.
 */
export default function RentalsPage() {
  const [params, setParams] = useSearchParams()
  const filters = parseRentalFilters(params)
  const inverted = isRangeInverted(filters)
  const rentals = useAdminRentals({ ...filters, liczba: PAGE_SIZE }, !inverted)

  const go = (next: RentalFilters) => setParams(toRentalSearchParams(next))
  /** Any filter change starts again from the first page. */
  const changeFilters = (patch: Partial<RentalFilters>) => go({ ...filters, ...patch, strona: 1 })
  const sort = filters.sort ?? DEFAULT_SORT
  const hasFilters = Boolean(filters.status || filters.q || filters.od || filters.do)
  const data = rentals.data

  return (
    <div className="flex flex-col gap-6">
      <header className="flex flex-col gap-4 xl:flex-row xl:items-center xl:justify-between">
        <div className="flex flex-col gap-1">
          <h1 className="text-h2 text-brand">Wypożyczenia i zamówienia</h1>
          <p className="text-body-ui text-muted">Wszystkie przejazdy i płatności klientów</p>
        </div>
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center">
          <SearchForm value={filters.q} onSearch={(q) => changeFilters({ q })} />
          <Button as="a" href={rentalsCsvUrl(filters)} variant="outline">
            Eksport CSV
          </Button>
        </div>
      </header>

      <div className="flex flex-col gap-4">
        <div role="group" aria-label="Status wypożyczeń" className="flex flex-wrap gap-2">
          {STATUS_FILTERS.map(({ value, label }) => (
            <Chip
              key={label}
              pressed={filters.status === value}
              onClick={() => changeFilters({ status: value })}
            >
              {label}
            </Chip>
          ))}
        </div>
        <div className="flex flex-wrap items-end gap-3">
          <Field
            type="date"
            label="Data od"
            value={filters.od ?? ''}
            onChange={(e) => changeFilters({ od: e.target.value || undefined })}
            wrapperClassName="w-44"
          />
          <Field
            type="date"
            label="Data do"
            value={filters.do ?? ''}
            error={inverted ? 'Data „do” nie może być wcześniejsza niż „od”.' : undefined}
            onChange={(e) => changeFilters({ do: e.target.value || undefined })}
            wrapperClassName="w-44"
          />
        </div>
      </div>

      {inverted && (
        <p className="text-body-ui text-muted">Popraw zakres dat, aby zobaczyć wypożyczenia.</p>
      )}
      {!inverted && rentals.isPending && (
        <div className="flex justify-center py-12">
          <Spinner size={32} />
        </div>
      )}
      {!inverted && rentals.isError && (
        <ErrorState message="Nie udało się pobrać wypożyczeń." onRetry={() => rentals.refetch()} />
      )}
      {!inverted && data && data.elementy.length === 0 && (
        <EmptyState
          icon={<Receipt size={24} />}
          title="Brak wypożyczeń"
          description={
            data.razem === 0
              ? 'Żadne wypożyczenie nie pasuje do wybranych filtrów.'
              : 'Ta strona nie zawiera wypożyczeń.'
          }
          action={
            hasFilters ? (
              <Button variant="outline" onClick={() => go({ strona: 1, sort: filters.sort })}>
                Wyczyść filtry
              </Button>
            ) : filters.strona > 1 ? (
              <Button variant="outline" onClick={() => go({ ...filters, strona: 1 })}>
                Wróć do pierwszej strony
              </Button>
            ) : undefined
          }
        />
      )}
      {!inverted && data && data.elementy.length > 0 && (
        <div
          aria-busy={rentals.isPlaceholderData}
          className="flex flex-col gap-4 transition-opacity aria-busy:opacity-60"
        >
          <RentalsTable
            items={data.elementy}
            sort={sort}
            onSort={(field) => changeFilters({ sort: nextSort(sort, field) })}
          />
          <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
            <p className="text-label text-muted">
              {`Pokazano ${(data.strona - 1) * data.liczba + 1}–${Math.min(data.strona * data.liczba, data.razem)} z ${COUNT.format(data.razem)} ${zamowienia(data.razem)}`}
            </p>
            <Pagination
              page={data.strona}
              pageCount={Math.ceil(data.razem / data.liczba)}
              onPageChange={(strona) => go({ ...filters, strona })}
            />
          </div>
        </div>
      )}
    </div>
  )
}

/** Search box from the design header; submits on Enter. Its text is re-synced when the URL's `q` changes. */
function SearchForm({
  value,
  onSearch,
}: {
  value: string | undefined
  onSearch: (q: string | undefined) => void
}) {
  const [text, setText] = useState(value ?? '')
  const [synced, setSynced] = useState(value)
  if (synced !== value) {
    setSynced(value)
    setText(value ?? '')
  }

  const submit = (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault()
    onSearch(text.trim() || undefined)
  }

  return (
    <form role="search" onSubmit={submit} className="relative">
      <Search
        aria-hidden
        size={18}
        className="text-muted absolute top-1/2 left-4 -translate-y-1/2"
      />
      <input
        type="search"
        name="q"
        aria-label="Szukaj wypożyczeń"
        placeholder="Szukaj…"
        maxLength={100}
        value={text}
        onChange={(e) => setText(e.target.value)}
        className="rounded-btn text-body-ui text-ink placeholder:text-muted focus-visible:border-brand border-line h-11 w-full border bg-white pr-4 pl-11 sm:w-72"
      />
    </form>
  )
}
