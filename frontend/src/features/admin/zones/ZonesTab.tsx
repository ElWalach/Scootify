import type { UseQueryResult } from '@tanstack/react-query'
import { Map as MapIcon, Pencil, Plus, Trash2 } from 'lucide-react'
import { useState } from 'react'
import { useAdminZones, useDeleteZone } from '../../../api/admin/zones'
import type { AdminZone } from '../../../api/admin/zones'
import { ApiError } from '../../../api/client'
import type { ZoneType } from '../../../api/types'
import { ScooterMap, ZONE_TYPE_LABEL } from '../../../components/map'
import { Badge, Button, EmptyState, ErrorState, Modal, Spinner } from '../../../components/ui'
import type { BadgeTone } from '../../../components/ui'
import { ZoneDrawLayer } from './ZoneDrawLayer'
import { ZoneEditorPanel } from './ZoneEditorPanel'
import { addPoint, openRing, removeLastPoint } from './polygon'
import type { Point } from './polygon'

const TYPE_TONE: Record<ZoneType, BadgeTone> = {
  parkowanie: 'success',
  popyt: 'warning',
  obszar: 'brand',
}

/** Polish plural of "hulajnoga": 1 hulajnoga, 2 hulajnogi, 5 hulajnóg. */
function hulajnogi(count: number): string {
  if (count === 1) return 'hulajnoga'
  const lastTwo = count % 100
  const last = count % 10
  return last >= 2 && last <= 4 && (lastTwo < 12 || lastTwo > 14) ? 'hulajnogi' : 'hulajnóg'
}

/**
 * What the editor works on: `zone: null` is a new zone. `session` changes on every start, so the form remounts with
 * fresh values even when a new zone is started again.
 */
type Editing = { zone: AdminZone | null; session: number }

/**
 * "Strefy" tab (`/api/admin/zones`): the map with all zones, a zone editor where the polygon is drawn by clicking,
 * the zone list and a delete confirmation (409 is shown as the server's message).
 */
export function ZonesTab() {
  const zones = useAdminZones()
  const remove = useDeleteZone()
  const [editing, setEditing] = useState<Editing | null>(null)
  const [points, setPoints] = useState<Point[]>([])
  const [drawing, setDrawing] = useState(false)
  const [toDelete, setToDelete] = useState<AdminZone | null>(null)

  const list = zones.data ?? []
  // The zone being edited is shown as the draft polygon instead of its stored shape.
  const mapZones = list.filter((zone) => zone.id !== editing?.zone?.id)

  const startCreate = () => {
    setEditing((previous) => ({ zone: null, session: (previous?.session ?? 0) + 1 }))
    setPoints([])
    setDrawing(true)
  }
  const startEdit = (zone: AdminZone) => {
    setEditing((previous) => ({ zone, session: (previous?.session ?? 0) + 1 }))
    setPoints(openRing(zone.wielokat))
    setDrawing(true)
  }
  const stopEditing = () => {
    setEditing(null)
    setPoints([])
    setDrawing(false)
  }

  const closeDelete = () => {
    setToDelete(null)
    remove.reset()
  }
  const confirmDelete = () => {
    if (!toDelete) return
    remove.mutate(toDelete.id, {
      onSuccess: () => {
        if (editing?.zone?.id === toDelete.id) stopEditing()
        closeDelete()
      },
    })
  }

  return (
    <div className="flex flex-col gap-6">
      <div className="grid gap-6 xl:grid-cols-[minmax(0,1fr)_380px]">
        <ScooterMap
          scooters={[]}
          zones={mapZones}
          className="border-line rounded-card h-96 border xl:h-[640px]"
        >
          {editing && (
            <ZoneDrawLayer
              points={points}
              drawing={drawing}
              onAdd={(point) => setPoints((current) => addPoint(current, point))}
            />
          )}
        </ScooterMap>

        <div className="flex flex-col gap-4">
          {editing && (
            <ZoneEditorPanel
              key={editing.session}
              zone={editing.zone}
              points={points}
              drawing={drawing}
              onUndo={() => setPoints(removeLastPoint)}
              onClear={() => setPoints([])}
              onFinish={() => setDrawing(false)}
              onResume={() => setDrawing(true)}
              onCancel={stopEditing}
              onSaved={stopEditing}
            />
          )}

          <section aria-labelledby="zones-list-heading" className="flex flex-col gap-3">
            <div className="flex items-center justify-between gap-3">
              <h2 id="zones-list-heading" className="text-h3 text-ink">
                Strefy
              </h2>
              <Button size="sm" variant="outline" onClick={startCreate}>
                <Plus aria-hidden size={16} />
                Dodaj strefę
              </Button>
            </div>
            <ZoneList
              zones={zones}
              list={list}
              onEdit={startEdit}
              onDelete={setToDelete}
              onAdd={startCreate}
            />
          </section>
        </div>
      </div>

      <Modal open={toDelete !== null} onClose={closeDelete} title="Usunąć strefę?">
        <div className="flex flex-col gap-4">
          <p className="text-body-ui text-ink">
            Strefa „{toDelete?.nazwa}” zostanie usunięta. Tej operacji nie można cofnąć.
          </p>
          {remove.isError && (
            <p
              role="alert"
              className="rounded-btn bg-danger-bg text-body-ui text-danger-fg px-4 py-3"
            >
              {remove.error instanceof ApiError
                ? remove.error.komunikat
                : 'Nie udało się usunąć strefy.'}
            </p>
          )}
          <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
            <Button variant="outline" onClick={closeDelete}>
              Anuluj
            </Button>
            <Button onClick={confirmDelete} loading={remove.isPending}>
              Usuń strefę
            </Button>
          </div>
        </div>
      </Modal>
    </div>
  )
}

type ZoneListProps = {
  zones: UseQueryResult<AdminZone[]>
  list: AdminZone[]
  onEdit: (zone: AdminZone) => void
  onDelete: (zone: AdminZone) => void
  onAdd: () => void
}

function ZoneList({ zones, list, onEdit, onDelete, onAdd }: ZoneListProps) {
  if (zones.isPending) {
    return (
      <div className="flex justify-center py-8">
        <Spinner size={32} />
      </div>
    )
  }
  if (zones.isError) {
    return <ErrorState message="Nie udało się pobrać stref." onRetry={() => zones.refetch()} />
  }
  if (list.length === 0) {
    return (
      <EmptyState
        icon={<MapIcon size={24} />}
        title="Brak stref"
        description="Narysuj pierwszą strefę na mapie."
        action={<Button onClick={onAdd}>Dodaj pierwszą strefę</Button>}
      />
    )
  }
  return (
    <ul className="flex flex-col gap-3">
      {list.map((zone) => (
        <li
          key={zone.id}
          className="rounded-card border-line flex flex-wrap items-center gap-3 border bg-white p-4"
        >
          <div className="flex min-w-0 flex-1 flex-col gap-1.5">
            <p className="text-ui text-ink truncate">{zone.nazwa}</p>
            <div className="text-label text-muted flex flex-wrap items-center gap-2">
              <Badge tone={TYPE_TONE[zone.typ]} dot={false}>
                {ZONE_TYPE_LABEL[zone.typ]}
              </Badge>
              <span>
                {zone.liczbaHulajnog} {hulajnogi(zone.liczbaHulajnog)}
              </span>
            </div>
          </div>
          <Button
            variant="outline"
            size="sm"
            aria-label={`Edytuj strefę ${zone.nazwa}`}
            onClick={() => onEdit(zone)}
          >
            <Pencil aria-hidden size={16} />
            Edytuj
          </Button>
          <Button
            variant="ghost"
            size="sm"
            aria-label={`Usuń strefę ${zone.nazwa}`}
            onClick={() => onDelete(zone)}
          >
            <Trash2 aria-hidden size={16} />
            Usuń
          </Button>
        </li>
      ))}
    </ul>
  )
}
