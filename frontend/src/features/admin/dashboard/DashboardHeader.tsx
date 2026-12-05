import { Bell, Search } from 'lucide-react'
import { useState } from 'react'
import type { FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { dailyRentalsCsvUrl } from '../../../api/admin/dashboard'
import { Button } from '../../../components/ui'
import { formatDashboardDate, toIsoDay } from './format'

type Props = { now: Date }

/** Title, date, fleet search (→ `/admin/flota?q=`), notifications placeholder and the daily CSV report. */
export function DashboardHeader({ now }: Props) {
  const navigate = useNavigate()
  const [query, setQuery] = useState('')
  const today = toIsoDay(now)

  const onSearch = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    navigate(`/admin/flota?q=${encodeURIComponent(query.trim())}`)
  }

  return (
    <header className="flex flex-col gap-4 xl:flex-row xl:items-center xl:justify-between">
      <div className="flex flex-col gap-1">
        <h1 className="text-h2 text-brand">Dashboard</h1>
        <p className="text-body-ui text-muted">{formatDashboardDate(now)}</p>
      </div>

      <div className="flex flex-col gap-3 sm:flex-row sm:items-center">
        <form role="search" onSubmit={onSearch} className="relative w-full sm:w-72">
          <label htmlFor="admin-search" className="sr-only">
            Szukaj hulajnogi
          </label>
          <Search
            aria-hidden
            size={18}
            className="text-muted pointer-events-none absolute top-1/2 left-3 -translate-y-1/2"
          />
          <input
            id="admin-search"
            type="search"
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            placeholder="Szukaj…"
            className="rounded-btn border-line text-body-ui placeholder:text-muted focus-visible:outline-accent text-ink h-11 w-full border bg-white pr-4 pl-10"
          />
        </form>

        <div className="flex items-center gap-3">
          <button
            type="button"
            aria-label="Powiadomienia"
            className="text-brand border-line hover:bg-surface focus-visible:outline-accent flex size-11 shrink-0 items-center justify-center rounded-full border bg-white"
          >
            <Bell aria-hidden size={20} />
          </button>
          <Button
            as="a"
            href={dailyRentalsCsvUrl(today)}
            variant="outline"
            className="flex-1 sm:flex-none"
          >
            Raport dzienny
          </Button>
        </div>
      </div>
    </header>
  )
}
