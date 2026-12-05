import { zodResolver } from '@hookform/resolvers/zod'
import { useForm, useWatch } from 'react-hook-form'
import { z } from 'zod'
import type { CreateTaskRequest } from '../../../api/admin/reports'
import { useCreateTask, useServiceStaff } from '../../../api/admin/reports'
import { useZones } from '../../../api/catalog'
import { Button, Field, Modal, SelectField, TextareaField } from '../../../components/ui'
import type { Priority } from '../../../components/ui'
import { PRIORITY } from '../../../components/ui/Badge'
import { errorMessage } from './board'

const TASK_TYPES: { value: CreateTaskRequest['typ']; label: string }[] = [
  { value: 'bateria', label: 'Bateria' },
  { value: 'relokacja', label: 'Relokacja' },
  { value: 'poza_strefa', label: 'Pojazd poza strefą' },
  { value: 'przeglad', label: 'Przegląd' },
]

const isPositiveInt = (raw: string) => /^\d+$/.test(raw) && Number(raw) > 0

/** `"3, 4 5"` → `[3, 4, 5]` (distinct); `null` when a token is not a positive integer. */
export function parseIds(raw: string): number[] | null {
  const tokens = raw.split(/[\s,]+/).filter(Boolean)
  return tokens.every(isPositiveInt) ? [...new Set(tokens.map(Number))] : null
}

/** Mirrors `POST /api/admin/tasks`: one scooter for most types; 1–50 scooters and a target zone for `relokacja`. */
const taskSchema = z
  .object({
    typ: z.enum(['bateria', 'relokacja', 'poza_strefa', 'przeglad']),
    priorytet: z.enum(['niski', 'sredni', 'wysoki', 'pilne']),
    hulajnogaId: z.string().trim(),
    hulajnogaIds: z.string().trim(),
    strefaDocelowaId: z.string(),
    przypisanyId: z.string(),
    notatka: z.string().trim().max(500, 'Notatka może mieć maksymalnie 500 znaków.'),
  })
  .superRefine((v, ctx) => {
    if (v.typ === 'relokacja') {
      const ids = parseIds(v.hulajnogaIds)
      if (!ids || ids.length === 0) {
        ctx.addIssue({
          code: 'custom',
          path: ['hulajnogaIds'],
          message: 'Podaj numery ID hulajnóg oddzielone przecinkami.',
        })
      } else if (ids.length > 50) {
        ctx.addIssue({
          code: 'custom',
          path: ['hulajnogaIds'],
          message: 'Wybierz od 1 do 50 hulajnóg.',
        })
      }
      if (!v.strefaDocelowaId) {
        ctx.addIssue({
          code: 'custom',
          path: ['strefaDocelowaId'],
          message: 'Wybierz strefę docelową.',
        })
      }
    } else if (!isPositiveInt(v.hulajnogaId)) {
      ctx.addIssue({ code: 'custom', path: ['hulajnogaId'], message: 'Podaj numer ID hulajnogi.' })
    }
  })

type TaskValues = z.infer<typeof taskSchema>

function toRequest(v: TaskValues): CreateTaskRequest {
  const body: CreateTaskRequest =
    v.typ === 'relokacja'
      ? {
          typ: 'relokacja',
          priorytet: v.priorytet,
          hulajnogaIds: parseIds(v.hulajnogaIds) ?? [],
          strefaDocelowaId: Number(v.strefaDocelowaId),
        }
      : { typ: v.typ, priorytet: v.priorytet, hulajnogaId: Number(v.hulajnogaId) }
  if (v.przypisanyId) body.przypisanyId = Number(v.przypisanyId)
  if (v.notatka) body.notatka = v.notatka
  return body
}

/** "Nowe zlecenie": a manual service task (`POST /api/admin/tasks`). The form mounts only while open. */
export function CreateTaskModal({ open, onClose }: { open: boolean; onClose: () => void }) {
  return (
    <Modal open={open} onClose={onClose} title="Nowe zlecenie serwisowe" className="max-w-lg">
      {open && <TaskForm onDone={onClose} />}
    </Modal>
  )
}

function TaskForm({ onDone }: { onDone: () => void }) {
  const staff = useServiceStaff()
  const zones = useZones()
  const create = useCreateTask()
  const {
    register,
    handleSubmit,
    control,
    formState: { errors },
  } = useForm<TaskValues>({
    resolver: zodResolver(taskSchema),
    defaultValues: {
      typ: 'bateria',
      priorytet: 'sredni',
      hulajnogaId: '',
      hulajnogaIds: '',
      strefaDocelowaId: '',
      przypisanyId: '',
      notatka: '',
    },
  })
  const relocation = useWatch({ control, name: 'typ' }) === 'relokacja'

  const onSubmit = handleSubmit((values) =>
    create.mutate(toRequest(values), { onSuccess: () => onDone() }),
  )

  return (
    <form onSubmit={onSubmit} noValidate className="flex flex-col gap-4">
      {create.isError && (
        <p role="alert" className="text-body-ui text-danger-fg">
          {errorMessage(create.error)}
        </p>
      )}
      <SelectField label="Rodzaj zlecenia" {...register('typ')}>
        {TASK_TYPES.map((t) => (
          <option key={t.value} value={t.value}>
            {t.label}
          </option>
        ))}
      </SelectField>
      <SelectField label="Priorytet" {...register('priorytet')}>
        {(Object.keys(PRIORITY) as Priority[]).map((p) => (
          <option key={p} value={p}>
            {PRIORITY[p].label}
          </option>
        ))}
      </SelectField>
      {relocation ? (
        <>
          <Field
            label="ID hulajnóg"
            hint="Numery oddzielone przecinkami, od 1 do 50."
            error={errors.hulajnogaIds?.message}
            {...register('hulajnogaIds')}
          />
          <SelectField
            label="Strefa docelowa"
            error={errors.strefaDocelowaId?.message}
            {...register('strefaDocelowaId')}
          >
            <option value="">Wybierz strefę</option>
            {(zones.data ?? []).map((z) => (
              <option key={z.id} value={z.id}>
                {z.nazwa}
              </option>
            ))}
          </SelectField>
        </>
      ) : (
        <Field
          label="ID hulajnogi"
          inputMode="numeric"
          error={errors.hulajnogaId?.message}
          {...register('hulajnogaId')}
        />
      )}
      <SelectField label="Serwisant (opcjonalnie)" {...register('przypisanyId')}>
        <option value="">Bez przypisania</option>
        {(staff.data?.elementy ?? []).map((s) => (
          <option key={s.id} value={s.id}>
            {s.imieNazwisko}
          </option>
        ))}
      </SelectField>
      <TextareaField
        label="Notatka (opcjonalnie)"
        error={errors.notatka?.message}
        {...register('notatka')}
      />
      <Button type="submit" fullWidth loading={create.isPending}>
        Utwórz zlecenie
      </Button>
    </form>
  )
}
