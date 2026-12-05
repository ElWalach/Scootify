import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { useSaveZone } from '../../../api/admin/zones'
import type { AdminZone } from '../../../api/admin/zones'
import { ApiError } from '../../../api/client'
import type { ZoneType } from '../../../api/types'
import { Button, Card, Field, SelectField } from '../../../components/ui'
import { ZONE_TYPE_LABEL } from '../../../components/map'
import { polygonProblem } from './polygon'
import type { Point } from './polygon'

const ZONE_TYPES = ['parkowanie', 'popyt', 'obszar'] as const satisfies ZoneType[]

/** Mirrors the name and type rules of `/api/admin/zones` (docs/api.md). */
const zoneFormSchema = z.object({
  nazwa: z
    .string()
    .trim()
    .min(1, 'Podaj nazwę strefy.')
    .max(100, 'Nazwa może mieć najwyżej 100 znaków.'),
  typ: z.enum(ZONE_TYPES, { error: 'Wybierz typ strefy.' }),
})
type ZoneFormValues = z.infer<typeof zoneFormSchema>

type ZoneEditorPanelProps = {
  /** The zone being edited, `null` for a new one. Remount (via `key`) to start over with another zone. */
  zone: AdminZone | null
  points: Point[]
  drawing: boolean
  onUndo: () => void
  onClear: () => void
  onFinish: () => void
  onResume: () => void
  onCancel: () => void
  onSaved: () => void
}

/**
 * Name, type and the drawing controls of one zone. The polygon itself is owned by the parent (it is drawn on the map);
 * saving needs a finished, valid polygon: `POST` for a new zone, `PUT` for an edited one.
 */
export function ZoneEditorPanel({
  zone,
  points,
  drawing,
  onUndo,
  onClear,
  onFinish,
  onResume,
  onCancel,
  onSaved,
}: ZoneEditorPanelProps) {
  const save = useSaveZone()
  const {
    register,
    handleSubmit,
    setError,
    formState: { errors },
  } = useForm<ZoneFormValues>({
    resolver: zodResolver(zoneFormSchema),
    defaultValues: { nazwa: zone?.nazwa ?? '', typ: zone?.typ ?? 'parkowanie' },
  })
  const problem = polygonProblem(points)

  const onSubmit = (values: ZoneFormValues) => {
    save.mutate(
      {
        id: zone?.id,
        body: { nazwa: values.nazwa.trim(), typ: values.typ, wielokat: points },
      },
      {
        onSuccess: onSaved,
        onError: (error) => {
          if (error instanceof ApiError && error.pola.nazwa) {
            setError('nazwa', { type: 'server', message: error.pola.nazwa })
          }
        },
      },
    )
  }

  const error = save.error
  const nameTaken = error instanceof ApiError && Boolean(error.pola.nazwa)
  const banner =
    error && !nameTaken
      ? error instanceof ApiError
        ? (error.pola.wielokat ?? error.komunikat)
        : error.message
      : undefined

  const status = drawing
    ? points.length === 0
      ? 'Kliknij mapę, aby dodać pierwszy punkt strefy.'
      : `Punktów: ${points.length}. Kliknij mapę, aby dodać kolejne, a potem „Zakończ rysowanie”.`
    : problem
      ? problem
      : `Kształt gotowy: ${points.length} punktów.`

  return (
    <Card className="flex flex-col gap-4">
      <h2 className="text-h3 text-brand">{zone ? 'Edycja strefy' : 'Nowa strefa'}</h2>
      <form onSubmit={handleSubmit(onSubmit)} noValidate className="flex flex-col gap-4">
        {banner && (
          <p
            role="alert"
            className="rounded-btn bg-danger-bg text-body-ui text-danger-fg px-4 py-3"
          >
            {banner}
          </p>
        )}
        <Field label="Nazwa strefy" error={errors.nazwa?.message} {...register('nazwa')} />
        <SelectField label="Typ strefy" error={errors.typ?.message} {...register('typ')}>
          {ZONE_TYPES.map((value) => (
            <option key={value} value={value}>
              {ZONE_TYPE_LABEL[value]}
            </option>
          ))}
        </SelectField>

        <div className="rounded-btn bg-surface flex flex-col gap-3 p-3">
          <p aria-live="polite" className="text-label text-ink">
            {status}
          </p>
          <div className="flex flex-wrap gap-2">
            {drawing ? (
              <>
                <Button variant="outline" size="sm" onClick={onUndo} disabled={points.length === 0}>
                  Cofnij punkt
                </Button>
                <Button
                  variant="outline"
                  size="sm"
                  onClick={onClear}
                  disabled={points.length === 0}
                >
                  Wyczyść
                </Button>
                <Button size="sm" onClick={onFinish}>
                  Zakończ rysowanie
                </Button>
              </>
            ) : (
              <Button variant="outline" size="sm" onClick={onResume}>
                Wznów rysowanie
              </Button>
            )}
          </div>
        </div>

        <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <Button variant="outline" onClick={onCancel}>
            Anuluj
          </Button>
          <Button type="submit" loading={save.isPending} disabled={drawing || problem !== null}>
            Zapisz strefę
          </Button>
        </div>
      </form>
    </Card>
  )
}
