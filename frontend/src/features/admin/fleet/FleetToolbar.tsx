import { Filter, Search } from 'lucide-react'
import { useEffect, useEffectEvent, useId, useState } from 'react'
import type { AdminModel, AdminZone } from '../../../api/admin/fleet'
import type { ScooterStatus } from '../../../components/ui'
import { Button, Chip, SelectField } from '../../../components/ui'
import { hasFleetFilters } from './query'
import type { FleetFilters } from './query'

const SEARCH_DEBOUNCE_MS = 300

/** Free-text search by code or serial (`q`); typing is debounced so each pause is one request. */
function SearchBox({ value, onSearch }: { value: string; onSearch: (q: string) => void }) {
  const id = useId()
  const [draft, setDraft] = useState(value)
  const [synced, setSynced] = useState(value)
  const search = useEffectEvent((q: string) => onSearch(q))

  // Back/forward or "clear filters" change the URL: show that value in the box (adjusted during render).
  if (value !== synced) {
    setSynced(value)
    setDraft(value)
  }
  useEffect(() => {
    if (draft.trim() === value) return
    const timer = setTimeout(() => search(draft.trim()), SEARCH_DEBOUNCE_MS)
    return () => clearTimeout(timer)
  }, [draft, value])

  return (
    <div className="rounded-btn border-line relative w-full bg-white sm:w-64">
      <label htmlFor={id} className="sr-only">
        Szukaj po kodzie lub numerze seryjnym
      </label>
      <Search
        aria-hidden
        size={18}
        className="text-muted absolute top-1/2 left-3 -translate-y-1/2"
      />
      <input
        id={id}
        type="search"
        maxLength={50}
        placeholder="Szukaj…"
        value={draft}
        onChange={(e) => setDraft(e.target.value)}
        className="text-body-ui placeholder:text-muted rounded-btn text-ink focus-visible:ring-brand h-11 w-full bg-transparent pr-3 pl-10 outline-none focus-visible:ring-2"
      />
    </div>
  )
}

/** Tabs of the design; `zarezerwowana` has no tab (it is still counted under "Wszystkie"). */
const STATUS_TABS: { status?: ScooterStatus; label: string }[] = [
  { label: 'Wszystkie' },
  { status: 'dostepna', label: 'Dostępne' },
  { status: 'w_uzyciu', label: 'W użyciu' },
  { status: 'do_naladowania', label: 'Do naładowania' },
  { status: 'w_serwisie', label: 'W serwisie' },
]

type Props = {
  filters: FleetFilters
  counts: Record<ScooterStatus | 'all', number | undefined>
  models: AdminModel[]
  zones: AdminZone[]
  onChange: (patch: Partial<FleetFilters>, replace?: boolean) => void
}

/** Search, status tabs with counts, the model/zone filter panel and the reset button. */
export function FleetToolbar({ filters, counts, models, zones, onChange }: Props) {
  const panelId = useId()
  const [panelOpen, setPanelOpen] = useState(Boolean(filters.model || filters.strefa))
  const active = hasFleetFilters(filters)

  return (
    <div className="flex flex-col gap-4">
      <div className="flex flex-wrap items-center gap-2">
        {STATUS_TABS.map(({ status, label }) => {
          const count = counts[status ?? 'all']
          return (
            <Chip
              key={label}
              pressed={filters.status === status}
              onClick={() => onChange({ status, strona: 1 })}
            >
              {label}
              {count !== undefined && ` (${count})`}
            </Chip>
          )
        })}
        <div className="ml-auto flex items-center gap-2">
          {active && (
            <Button
              variant="ghost"
              size="sm"
              onClick={() =>
                onChange({
                  q: '',
                  status: undefined,
                  model: undefined,
                  strefa: undefined,
                  strona: 1,
                })
              }
            >
              Wyczyść filtry
            </Button>
          )}
          <Chip
            pressed={panelOpen}
            aria-expanded={panelOpen}
            aria-controls={panelId}
            onClick={() => setPanelOpen((open) => !open)}
          >
            <Filter aria-hidden size={16} />
            Filtry
          </Chip>
        </div>
      </div>

      <div className="flex flex-wrap items-end gap-3">
        <SearchBox value={filters.q} onSearch={(q) => onChange({ q, strona: 1 }, true)} />
        {panelOpen && (
          <div id={panelId} className="grid w-full gap-3 sm:w-auto sm:grid-cols-2">
            <SelectField
              label="Model"
              className="sm:w-56"
              value={filters.model ?? ''}
              onChange={(e) =>
                onChange({ model: e.target.value ? Number(e.target.value) : undefined, strona: 1 })
              }
            >
              <option value="">Wszystkie modele</option>
              {models.map((m) => (
                <option key={m.id} value={m.id}>
                  {m.producent} {m.nazwa}
                </option>
              ))}
            </SelectField>
            <SelectField
              label="Strefa"
              className="sm:w-56"
              value={filters.strefa ?? ''}
              onChange={(e) =>
                onChange({ strefa: e.target.value ? Number(e.target.value) : undefined, strona: 1 })
              }
            >
              <option value="">Wszystkie strefy</option>
              {zones.map((z) => (
                <option key={z.id} value={z.id}>
                  {z.nazwa}
                </option>
              ))}
            </SelectField>
          </div>
        )}
      </div>
    </div>
  )
}
