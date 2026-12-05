import { zodResolver } from '@hookform/resolvers/zod'
import { TriangleAlert } from 'lucide-react'
import { useId, useState } from 'react'
import type { ReactNode } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { useCreateScooter, useUpdateScooter } from '../../../api/admin/fleet'
import type { AdminModel, AdminScooter, AdminZone } from '../../../api/admin/fleet'
import { ApiError } from '../../../api/client'
import { DEFAULT_CENTER } from '../../../components/map/ScooterMap'
import type { LatLng } from '../../../components/map/types'
import { Button, Field, SelectField } from '../../../components/ui'
import { DeleteScooterDialog } from './DeleteScooterDialog'
import { LocationPicker } from './LocationPicker'
import { QrPanel } from './QrPanel'
import { StatusHistory } from './StatusHistory'
import { StatusSection } from './StatusSection'
import { buildScooterSchema, todayIso, toScooterInput } from './schema'
import type { ScooterFormValues } from './schema'

const createSchema = buildScooterSchema(false)
const editSchema = buildScooterSchema(true)
const GENERIC_ERROR = 'Coś poszło nie tak. Spróbuj ponownie.'
const FORM_FIELDS = [
  'kodQr',
  'modelId',
  'numerSeryjny',
  'dataZakupu',
  'strefaId',
  'bateria',
  'szerokosc',
  'dlugosc',
  'status',
] as const satisfies readonly (keyof ScooterFormValues)[]

function toFormValues(scooter?: AdminScooter): ScooterFormValues {
  if (!scooter) {
    return {
      kodQr: '',
      modelId: 0, // placeholder option "Wybierz model" has value 0
      numerSeryjny: '',
      dataZakupu: todayIso(),
      strefaId: 0,
      bateria: 100,
      szerokosc: DEFAULT_CENTER.lat,
      dlugosc: DEFAULT_CENTER.lng,
      status: 'dostepna',
    }
  }
  return {
    kodQr: scooter.kodQr,
    modelId: scooter.model.id,
    numerSeryjny: scooter.numerSeryjny,
    dataZakupu: scooter.dataZakupu,
    strefaId: scooter.strefa.id,
    bateria: scooter.bateria,
    szerokosc: scooter.szerokosc,
    dlugosc: scooter.dlugosc,
    status: scooter.status,
  }
}

function Section({ id, title, children }: { id: string; title: string; children: ReactNode }) {
  return (
    <section aria-labelledby={id} className="flex flex-col gap-4">
      <h2 id={id} className="text-h3 text-ink">
        {title}
      </h2>
      {children}
    </section>
  )
}

type Props = { scooter?: AdminScooter; models: AdminModel[]; zones: AdminZone[] }

/** Create (`scooter` undefined) and edit form of a scooter, laid out as in design admin-03. */
export function ScooterForm({ scooter, models, zones }: Props) {
  const isEdit = scooter !== undefined
  const navigate = useNavigate()
  const notice = (useLocation().state as { notice?: string } | null)?.notice
  const create = useCreateScooter()
  const update = useUpdateScooter(scooter?.id ?? 0)
  const [message, setMessage] = useState<string | undefined>(notice)
  const [banner, setBanner] = useState<string>()
  const [deleting, setDeleting] = useState<AdminScooter | null>(null)
  const ids = { form: useId(), kod: useId(), battery: useId() }

  const {
    register,
    handleSubmit,
    reset,
    setError,
    setValue,
    control,
    formState: { errors },
  } = useForm<ScooterFormValues>({
    resolver: zodResolver(isEdit ? editSchema : createSchema),
    defaultValues: toFormValues(scooter),
  })
  const status = useWatch({ control, name: 'status' })
  const battery = useWatch({ control, name: 'bateria' })
  const lat = useWatch({ control, name: 'szerokosc' })
  const lng = useWatch({ control, name: 'dlugosc' })
  const point: LatLng = Number.isFinite(lat) && Number.isFinite(lng) ? { lat, lng } : DEFAULT_CENTER

  /** Server field errors land on their field; anything else (or an unknown field) shows as a banner. */
  const showServerError = (error: unknown) => {
    if (!(error instanceof ApiError)) return setBanner(GENERIC_ERROR)
    const keys = Object.keys(error.pola)
    let unmapped = keys.length === 0
    for (const key of keys) {
      if ((FORM_FIELDS as readonly string[]).includes(key)) {
        setError(key as keyof ScooterFormValues, { type: 'server', message: error.pola[key] })
      } else {
        unmapped = true
      }
    }
    if (unmapped) setBanner(error.komunikat)
  }

  const onSubmit = async (values: ScooterFormValues) => {
    setBanner(undefined)
    setMessage(undefined)
    try {
      if (scooter) {
        // The status is not part of PUT: send the stored one (a different value would be refused).
        const updated = await update.mutateAsync(toScooterInput(values, scooter.status))
        reset(toFormValues(updated))
        setMessage('Zapisano zmiany.')
      } else {
        const created = await create.mutateAsync(toScooterInput(values, values.status))
        navigate(`/admin/flota/${created.id}`, {
          replace: true,
          state: { notice: `Dodano hulajnogę ${created.kodQr}.` },
        })
      }
    } catch (error) {
      showServerError(error)
    }
  }

  const title = isEdit ? `Edytuj hulajnogę ${scooter.kodQr}` : 'Nowa hulajnoga'

  return (
    <>
      <header className="flex flex-wrap items-end justify-between gap-4">
        <div className="flex flex-col gap-1">
          <nav aria-label="Ścieżka">
            <ol className="text-label text-muted flex gap-2">
              <li>
                <Link to="/admin/flota" className="hover:text-brand">
                  Flota
                </Link>
              </li>
              <li aria-hidden>/</li>
              <li aria-current="page">{isEdit ? scooter.kodQr : 'Nowa'}</li>
            </ol>
          </nav>
          <h1 className="text-h2 text-brand">{title}</h1>
        </div>
        <div className="flex gap-3">
          <Button variant="ghost" as={Link} to="/admin/flota">
            Anuluj
          </Button>
          <Button
            type="submit"
            form={ids.form}
            loading={isEdit ? update.isPending : create.isPending}
          >
            {isEdit ? 'Zapisz zmiany' : 'Dodaj hulajnogę'}
          </Button>
        </div>
      </header>

      <form
        id={ids.form}
        noValidate
        onSubmit={handleSubmit(onSubmit)}
        className="grid items-start gap-6 lg:grid-cols-[minmax(0,1fr)_360px]"
      >
        <div className="rounded-card border-line flex flex-col gap-8 border bg-white p-6">
          {banner && (
            <p
              role="alert"
              className="rounded-btn bg-danger-bg text-body-ui text-danger-fg px-4 py-3"
            >
              {banner}
            </p>
          )}
          {message && (
            <p
              role="status"
              className="rounded-btn bg-success-bg text-body-ui text-success-fg px-4 py-3"
            >
              {message}
            </p>
          )}

          <Section id="data-heading" title="Dane pojazdu">
            <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
              <Field
                id={ids.kod}
                label="ID pojazdu (kod QR)"
                placeholder={isEdit ? undefined : 'SC-0042'}
                hint={isEdit ? undefined : 'Puste pole: nadamy kolejny kod SC-NNNN.'}
                autoComplete="off"
                error={errors.kodQr?.message}
                {...register('kodQr')}
              />
              <SelectField
                label="Model"
                error={errors.modelId?.message}
                {...register('modelId', { valueAsNumber: true })}
              >
                <option value={0}>Wybierz model</option>
                {models.map((m) => (
                  <option key={m.id} value={m.id}>
                    {m.producent} {m.nazwa}
                  </option>
                ))}
              </SelectField>
              <Field
                label="Numer seryjny"
                error={errors.numerSeryjny?.message}
                {...register('numerSeryjny')}
              />
              <Field
                type="date"
                label="Data zakupu"
                max={todayIso()}
                error={errors.dataZakupu?.message}
                {...register('dataZakupu')}
              />
              <SelectField
                label="Strefa"
                error={errors.strefaId?.message}
                {...register('strefaId', { valueAsNumber: true })}
              >
                <option value={0}>Wybierz strefę</option>
                {zones.map((z) => (
                  <option key={z.id} value={z.id}>
                    {z.nazwa}
                  </option>
                ))}
              </SelectField>
            </div>
          </Section>

          <StatusSection
            scooter={scooter}
            register={register}
            selected={status}
            error={errors.status?.message}
            onChanged={(next) => setValue('status', next)}
          />

          <Section id="params-heading" title="Parametry">
            <div className="flex flex-col gap-2">
              <div className="flex items-center justify-between">
                <label htmlFor={ids.battery} className="text-label text-ink">
                  Bateria
                </label>
                <output htmlFor={ids.battery} className="text-body-ui text-ink font-semibold">
                  {Number.isFinite(battery) ? `${battery}%` : '—'}
                </output>
              </div>
              <input
                id={ids.battery}
                type="range"
                min={0}
                max={100}
                step={1}
                aria-invalid={errors.bateria ? true : undefined}
                aria-describedby={errors.bateria ? `${ids.battery}-error` : undefined}
                className="accent-brand w-full"
                {...register('bateria', { valueAsNumber: true })}
              />
              {errors.bateria && (
                <p id={`${ids.battery}-error`} role="alert" className="text-label text-danger-fg">
                  {errors.bateria.message}
                </p>
              )}
            </div>
          </Section>

          {scooter && (
            <div className="rounded-card bg-danger-bg flex flex-wrap items-center justify-between gap-4 p-4">
              <p className="text-body-ui text-danger-fg flex items-center gap-3">
                <TriangleAlert aria-hidden size={20} />
                Usuń pojazd z systemu — operacja nieodwracalna
              </p>
              <button
                type="button"
                onClick={() => setDeleting(scooter)}
                className="rounded-btn text-body-ui border-danger-fg text-danger-fg hover:bg-surface inline-flex h-11 items-center border bg-white px-5 font-semibold"
              >
                Usuń pojazd
              </button>
            </div>
          )}
        </div>

        <div className="flex flex-col gap-6">
          <section
            aria-labelledby="location-heading"
            className="rounded-card border-line flex flex-col gap-4 border bg-white p-5"
          >
            <h2 id="location-heading" className="text-h3 text-ink">
              Lokalizacja
            </h2>
            <LocationPicker
              value={point}
              onChange={(next) => {
                setValue('szerokosc', Number(next.lat.toFixed(6)), {
                  shouldDirty: true,
                  shouldValidate: true,
                })
                setValue('dlugosc', Number(next.lng.toFixed(6)), {
                  shouldDirty: true,
                  shouldValidate: true,
                })
              }}
            />
            <div className="grid grid-cols-2 gap-3">
              <Field
                type="number"
                step="any"
                label="Szerokość (lat)"
                error={errors.szerokosc?.message}
                {...register('szerokosc', { valueAsNumber: true })}
              />
              <Field
                type="number"
                step="any"
                label="Długość (lng)"
                error={errors.dlugosc?.message}
                {...register('dlugosc', { valueAsNumber: true })}
              />
            </div>
            <p className="text-label text-muted">Kliknij na mapie, aby ustawić punkt.</p>
          </section>

          {scooter && <QrPanel code={scooter.kodQr} />}
          {scooter && <StatusHistory scooterId={scooter.id} />}
        </div>
      </form>

      <DeleteScooterDialog
        scooter={deleting}
        onClose={() => setDeleting(null)}
        onDeleted={() => navigate('/admin/flota')}
      />
    </>
  )
}
