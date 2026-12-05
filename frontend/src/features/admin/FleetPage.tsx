import { Plus } from 'lucide-react'
import { useCallback, useMemo, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import {
  useAdminModels,
  useAdminScooters,
  useAdminZones,
  useFleetCounts,
} from '../../api/admin/fleet'
import type { AdminScooter } from '../../api/admin/fleet'
import { Button, EmptyState, ErrorState, Pagination, Spinner } from '../../components/ui'
import { DeleteScooterDialog } from './fleet/DeleteScooterDialog'
import { FleetTable } from './fleet/FleetTable'
import { FleetToolbar } from './fleet/FleetToolbar'
import type { FleetFilters } from './fleet/query'
import {
  PAGE_SIZE,
  formatCount,
  hasFleetFilters,
  plural,
  readFleetFilters,
  toScooterQuery,
  writeFleetFilters,
} from './fleet/query'

/** `/admin/flota` – fleet list with search, status tabs, filters, sorting, pagination and delete (spec A-2). */
export default function FleetPage() {
  const [params, setParams] = useSearchParams()
  const filters = useMemo(() => readFleetFilters(params), [params])
  const list = useAdminScooters(toScooterQuery(filters))
  const counts = useFleetCounts()
  const models = useAdminModels()
  const zones = useAdminZones()
  const [toDelete, setToDelete] = useState<AdminScooter | null>(null)
  const [notice, setNotice] = useState<string | null>(null)

  const update = useCallback(
    (patch: Partial<FleetFilters>, replace = false) =>
      setParams((prev) => writeFleetFilters({ ...readFleetFilters(prev), ...patch }), { replace }),
    [setParams],
  )

  const total = counts.all
  const data = list.data
  const from = data ? (data.strona - 1) * PAGE_SIZE + 1 : 0
  const to = data ? Math.min(data.strona * PAGE_SIZE, data.razem) : 0

  return (
    <div className="flex flex-col gap-6">
      <header className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="text-h2 text-brand">Flota pojazdów</h1>
          {total !== undefined && (
            <p className="text-body-ui text-muted">
              {formatCount(total)} {plural(total, ['hulajnoga', 'hulajnogi', 'hulajnóg'])} w
              systemie
            </p>
          )}
        </div>
        <Button as={Link} to="/admin/flota/nowa">
          <Plus aria-hidden size={18} />
          Dodaj hulajnogę
        </Button>
      </header>

      <FleetToolbar
        filters={filters}
        counts={counts}
        models={models.data ?? []}
        zones={zones.data ?? []}
        onChange={update}
      />

      {notice && (
        <p
          role="status"
          className="rounded-btn bg-success-bg text-body-ui text-success-fg px-4 py-3"
        >
          {notice}
        </p>
      )}

      {list.isPending && (
        <div className="flex justify-center py-12">
          <Spinner size={32} />
        </div>
      )}

      {list.isError && <ErrorState onRetry={() => list.refetch()} />}

      {data && data.razem === 0 && (
        <EmptyState
          title="Brak hulajnóg"
          description={
            hasFleetFilters(filters)
              ? 'Zmień wyszukiwanie lub filtry.'
              : 'W systemie nie ma jeszcze hulajnóg.'
          }
          action={
            hasFleetFilters(filters) ? (
              <Button
                variant="outline"
                onClick={() =>
                  update({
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
            ) : (
              <Button as={Link} to="/admin/flota/nowa">
                Dodaj hulajnogę
              </Button>
            )
          }
        />
      )}

      {data && data.razem > 0 && (
        <>
          <FleetTable
            scooters={data.elementy}
            sort={filters.sort}
            onSort={(sort) => update({ sort, strona: 1 })}
            onDelete={setToDelete}
          />
          <div className="flex flex-wrap items-center justify-between gap-4">
            <p className="text-body-ui text-muted">
              Pokazano {from}–{to} z {data.razem}{' '}
              {plural(data.razem, ['pojazd', 'pojazdy', 'pojazdów'])}
            </p>
            <Pagination
              page={data.strona}
              pageCount={Math.ceil(data.razem / PAGE_SIZE)}
              onPageChange={(strona) => update({ strona })}
            />
          </div>
        </>
      )}

      <DeleteScooterDialog
        scooter={toDelete}
        onClose={() => setToDelete(null)}
        onDeleted={(scooter) => {
          setToDelete(null)
          setNotice(`Usunięto hulajnogę ${scooter.kodQr}.`)
        }}
      />
    </div>
  )
}
