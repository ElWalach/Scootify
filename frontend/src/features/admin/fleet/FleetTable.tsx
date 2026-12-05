import clsx from 'clsx'
import { ArrowDown, ArrowUp, ArrowUpDown, Pencil, X } from 'lucide-react'
import { Link } from 'react-router-dom'
import type { AdminScooter, FleetSort } from '../../../api/admin/fleet'
import { LOW_BATTERY_THRESHOLD } from '../../../components/map/pins'
import { StatusBadge } from '../../../components/ui'
import { formatDateTime, formatPercent } from '../../../lib/format'

type Props = {
  scooters: AdminScooter[]
  sort: FleetSort
  onSort: (sort: FleetSort) => void
  onDelete: (scooter: AdminScooter) => void
}

const HEAD = 'text-label text-muted px-4 py-3 text-left font-semibold tracking-wide uppercase'

/** Clicking ID toggles code order; clicking Bateria toggles battery order (the backend has no descending code sort). */
const idSort = (sort: FleetSort): FleetSort => (sort === 'kodQr' ? 'id' : 'kodQr')
const batterySort = (sort: FleetSort): FleetSort => (sort === '-bateria' ? 'bateria' : '-bateria')

function SortHead({
  label,
  active,
  ascending,
  onClick,
}: {
  label: string
  active: boolean
  ascending: boolean
  onClick: () => void
}) {
  const Icon = active ? (ascending ? ArrowUp : ArrowDown) : ArrowUpDown
  return (
    <button
      type="button"
      onClick={onClick}
      className={clsx('hover:text-ink inline-flex items-center gap-1.5', active && 'text-brand')}
    >
      {label}
      <Icon aria-hidden size={14} />
    </button>
  )
}

function BatteryBar({ value }: { value: number }) {
  return (
    <div className="flex items-center gap-3">
      <div aria-hidden className="bg-line h-1.5 w-20 overflow-hidden rounded-full">
        <div
          className={clsx(
            'h-full rounded-full',
            value < LOW_BATTERY_THRESHOLD ? 'bg-warning-fg' : 'bg-success-fg',
          )}
          style={{ width: `${value}%` }}
        />
      </div>
      <span className="text-body-ui font-semibold tabular-nums">{formatPercent(value)}</span>
    </div>
  )
}

const ICON_BUTTON = 'rounded-btn text-ink hover:bg-surface flex size-8 items-center justify-center'

/** Sortable admin table of scooters (design: admin-02-fleet). */
export function FleetTable({ scooters, sort, onSort, onDelete }: Props) {
  return (
    <div className="rounded-card border-line overflow-x-auto border bg-white">
      <table className="w-full min-w-[820px] border-collapse">
        <thead className="bg-surface border-line border-b">
          <tr>
            <th scope="col" className={HEAD} aria-sort={sort === 'kodQr' ? 'ascending' : 'none'}>
              <SortHead
                label="ID"
                active={sort === 'kodQr'}
                ascending
                onClick={() => onSort(idSort(sort))}
              />
            </th>
            <th scope="col" className={HEAD}>
              Model
            </th>
            <th scope="col" className={HEAD}>
              Status
            </th>
            <th
              scope="col"
              className={HEAD}
              aria-sort={
                sort === '-bateria' ? 'descending' : sort === 'bateria' ? 'ascending' : 'none'
              }
            >
              <SortHead
                label="Bateria"
                active={sort === 'bateria' || sort === '-bateria'}
                ascending={sort === 'bateria'}
                onClick={() => onSort(batterySort(sort))}
              />
            </th>
            <th scope="col" className={HEAD}>
              Strefa
            </th>
            <th scope="col" className={HEAD}>
              Ostatni przejazd
            </th>
            <th scope="col" className={HEAD}>
              <span className="sr-only">Akcje</span>
            </th>
          </tr>
        </thead>
        <tbody>
          {scooters.map((s) => (
            <tr key={s.id} className="border-line hover:bg-surface/60 border-b last:border-b-0">
              <td className="px-4 py-4">
                <Link
                  to={`/admin/flota/${s.id}`}
                  className="text-body-ui hover:text-brand text-ink font-bold"
                >
                  {s.kodQr}
                </Link>
              </td>
              <td className="text-body-ui text-ink px-4 py-4">
                {s.model.producent} {s.model.nazwa}
              </td>
              <td className="px-4 py-4">
                <StatusBadge status={s.status} />
              </td>
              <td className="px-4 py-4">
                <BatteryBar value={s.bateria} />
              </td>
              <td className="text-body-ui text-ink px-4 py-4">{s.strefa.nazwa}</td>
              <td className="text-body-ui text-ink px-4 py-4 whitespace-nowrap">
                {s.ostatniPrzejazd ? formatDateTime(s.ostatniPrzejazd) : '—'}
              </td>
              <td className="px-4 py-4">
                <div className="flex justify-end gap-1">
                  <Link
                    to={`/admin/flota/${s.id}`}
                    aria-label={`Edytuj ${s.kodQr}`}
                    className={ICON_BUTTON}
                  >
                    <Pencil aria-hidden size={16} />
                  </Link>
                  <button
                    type="button"
                    aria-label={`Usuń ${s.kodQr}`}
                    onClick={() => onDelete(s)}
                    className={clsx(ICON_BUTTON, 'text-danger-fg')}
                  >
                    <X aria-hidden size={16} />
                  </button>
                </div>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
