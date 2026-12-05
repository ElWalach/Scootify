import { useParams } from 'react-router-dom'
import { useAdminModels, useAdminScooter, useAdminZones } from '../../api/admin/fleet'
import { ApiError } from '../../api/client'
import { ErrorState, Spinner } from '../../components/ui'
import { ScooterForm } from './fleet/ScooterForm'

/** `/admin/flota/nowa` (create) and `/admin/flota/:id` (edit) – spec A-3. */
export default function ScooterFormPage() {
  const { id } = useParams()
  const isEdit = id !== undefined
  const scooterId = isEdit ? Number(id) : undefined
  const invalidId = isEdit && !(Number.isInteger(scooterId) && (scooterId ?? 0) > 0)
  const detail = useAdminScooter(invalidId ? undefined : scooterId)
  const models = useAdminModels()
  const zones = useAdminZones()

  const notFound = invalidId || (detail.error instanceof ApiError && detail.error.status === 404)
  if (notFound) {
    return (
      <ErrorState
        title="Nie znaleziono hulajnogi"
        message="Ta hulajnoga nie istnieje lub została usunięta."
      />
    )
  }
  if (isEdit && detail.isError) return <ErrorState onRetry={() => detail.refetch()} />
  if (models.isError || zones.isError) {
    return <ErrorState onRetry={() => void Promise.all([models.refetch(), zones.refetch()])} />
  }
  if (
    models.isPending ||
    zones.isPending ||
    (isEdit && detail.isPending) ||
    !models.data ||
    !zones.data
  ) {
    return (
      <div className="flex justify-center py-12">
        <Spinner size={32} />
      </div>
    )
  }

  return (
    <div className="flex flex-col gap-6">
      <ScooterForm
        key={detail.data?.id ?? 'new'}
        scooter={isEdit ? detail.data : undefined}
        models={models.data}
        zones={zones.data}
      />
    </div>
  )
}
