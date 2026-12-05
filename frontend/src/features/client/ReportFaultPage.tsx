import { zodResolver } from '@hookform/resolvers/zod'
import { CircleCheck } from 'lucide-react'
import { useState } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { Link, useSearchParams } from 'react-router-dom'
import { z } from 'zod'
import { useScooter } from '../../api/catalog'
import { ApiError } from '../../api/client'
import { useCreateReport, useLastScooter, useUploadReportPhoto } from '../../api/reports'
import type { CreateReportRequest, Report } from '../../api/reports'
import {
  Button,
  Checkbox,
  Chip,
  PriorityBadge,
  ReportStatusBadge,
  TextareaField,
} from '../../components/ui'
import { PhotoPicker } from './reports/PhotoPicker'
import { ReportsHeader } from './reports/ReportsHeader'
import { ScooterPicker } from './reports/ScooterPicker'
import { REPORT_CATEGORIES, categoryLabel } from './reports/categories'

const CATEGORY_VALUES = REPORT_CATEGORIES.map((c) => c.value) as [
  (typeof REPORT_CATEGORIES)[number]['value'],
  ...(typeof REPORT_CATEGORIES)[number]['value'][],
]

/** Mirrors the backend rules of `POST /api/reports` (opis ≤ 1000, required for `inne`). */
const reportSchema = z
  .object({
    kodQr: z.string().trim(),
    kategoria: z.enum(CATEGORY_VALUES, { error: 'Wybierz rodzaj usterki.' }),
    opis: z.string().trim().max(1000, 'Opis może mieć maksymalnie 1000 znaków.'),
    niezdatna: z.boolean(),
  })
  .refine((v) => v.kategoria !== 'inne' || v.opis.length > 0, {
    path: ['opis'],
    message: 'Opisz problem, gdy wybierasz „Inne”.',
  })

type ReportValues = z.infer<typeof reportSchema>

const positiveInt = (raw: string | null) =>
  raw && /^\d+$/.test(raw) && Number(raw) > 0 ? Number(raw) : undefined

export default function ReportFaultPage() {
  const [params] = useSearchParams()
  const rawParam = params.get('hulajnoga')?.trim() || null
  const paramId = positiveInt(rawParam)
  const paramCode = rawParam && paramId === undefined ? rawParam : undefined

  const fromParam = useScooter(paramId)
  const lastRide = useLastScooter(paramId === undefined && paramCode === undefined)
  const defaultScooter = paramId !== undefined ? fromParam.data : (lastRide.data ?? undefined)
  const loadingDefault =
    paramId !== undefined ? fromParam.isPending : paramCode === undefined && lastRide.isPending

  const [changing, setChanging] = useState(false)
  const manual = changing || (!loadingDefault && !defaultScooter)

  const createReport = useCreateReport()
  const uploadPhoto = useUploadReportPhoto()
  const [photo, setPhoto] = useState<File | null>(null)
  const [formError, setFormError] = useState<string>()
  const [done, setDone] = useState<{ report: Report; photoFailed: boolean }>()

  const {
    register,
    handleSubmit,
    setError,
    setValue,
    control,
    formState: { errors },
  } = useForm<ReportValues>({
    resolver: zodResolver(reportSchema),
    defaultValues: { kodQr: paramCode ?? '', opis: '', niezdatna: false },
  })
  const kategoria = useWatch({ control, name: 'kategoria' })

  const onSubmit = async (values: ReportValues) => {
    setFormError(undefined)
    const scooter: Pick<CreateReportRequest, 'hulajnogaId' | 'kodQr'> = manual
      ? { kodQr: values.kodQr }
      : { hulajnogaId: defaultScooter?.id }
    if (manual && !values.kodQr) {
      setError('kodQr', { message: 'Podaj kod hulajnogi, np. SC-0427.' })
      return
    }
    let report: Report
    try {
      report = await createReport.mutateAsync({
        ...scooter,
        kategoria: values.kategoria,
        opis: values.opis || undefined,
        niezdatna: values.niezdatna,
      })
    } catch (error) {
      if (!(error instanceof ApiError)) return setFormError('Coś poszło nie tak. Spróbuj ponownie.')
      const fieldErrors = [
        ['kategoria', error.pola.kategoria],
        ['opis', error.pola.opis],
        [
          'kodQr',
          error.pola.kodQr ??
            error.pola.hulajnogaId ??
            (error.status === 404 && manual ? error.komunikat : undefined),
        ],
      ] as const
      let mapped = false
      for (const [name, message] of fieldErrors) {
        if (message) {
          setError(name, { message })
          mapped = true
        }
      }
      if (!mapped) setFormError(error.komunikat)
      return
    }
    // The report exists now – a failed photo upload must not hide that.
    let photoFailed = false
    if (photo) {
      try {
        report = await uploadPhoto.mutateAsync({ id: report.id, file: photo })
      } catch {
        photoFailed = true
      }
    }
    setDone({ report, photoFailed })
  }

  if (done) return <SuccessScreen {...done} />

  const submitting = createReport.isPending || uploadPhoto.isPending
  const hint = paramId !== undefined ? 'Wybrana hulajnoga' : 'Ostatni przejazd'

  return (
    <div className="flex flex-col gap-4 px-5 pt-3 pb-8 lg:mx-auto lg:w-full lg:max-w-5xl lg:px-8 lg:pt-6">
      <ReportsHeader title="Zgłoś usterkę" />
      <form onSubmit={handleSubmit(onSubmit)} noValidate className="flex flex-col gap-4">
        <ScooterPicker
          scooter={defaultScooter}
          hint={hint}
          loading={loadingDefault}
          manual={manual}
          onToggleManual={() => setChanging((v) => !v)}
          codeError={errors.kodQr?.message}
          codeInput={register('kodQr')}
        />

        <div role="group" aria-labelledby="kategoria-label" className="flex flex-col gap-3">
          <span id="kategoria-label" className="text-ui text-ink">
            Rodzaj usterki
          </span>
          <div className="flex flex-wrap gap-2">
            {REPORT_CATEGORIES.map(({ value, label, icon: Icon }) => (
              <Chip
                key={value}
                pressed={kategoria === value}
                onClick={() => setValue('kategoria', value, { shouldValidate: true })}
              >
                <Icon aria-hidden size={16} />
                {label}
              </Chip>
            ))}
          </div>
          {errors.kategoria && (
            <p role="alert" className="text-label text-danger-fg">
              {errors.kategoria.message}
            </p>
          )}
        </div>

        <TextareaField
          label={kategoria === 'inne' ? 'Opis problemu (wymagany)' : 'Opis problemu'}
          placeholder="Opisz, co się stało…"
          rows={3}
          maxLength={1000}
          error={errors.opis?.message}
          {...register('opis')}
        />

        <PhotoPicker file={photo} onChange={setPhoto} />

        <Checkbox
          label={
            <>
              Pojazd niezdatny do jazdy
              <span className="text-label text-muted block">
                Zaznacz, jeśli nie da się nim jechać – zniknie z mapy, dopóki serwis go nie naprawi.
              </span>
            </>
          }
          {...register('niezdatna')}
        />

        {formError && (
          <p role="alert" className="bg-danger-bg text-danger-fg text-body-ui rounded-btn p-3">
            {formError}
          </p>
        )}
        <Button type="submit" fullWidth loading={submitting}>
          Wyślij zgłoszenie
        </Button>
      </form>
    </div>
  )
}

function SuccessScreen({ report, photoFailed }: { report: Report; photoFailed: boolean }) {
  return (
    <div className="flex flex-col items-center gap-5 px-5 py-12 text-center" aria-live="polite">
      <CircleCheck aria-hidden size={56} className="text-success-fg" />
      <div className="flex flex-col gap-1">
        <h1 className="text-h3 font-display text-brand">Zgłoszenie wysłane</h1>
        <p className="text-body-ui text-muted">
          Dziękujemy! Zgłoszenie nr {report.id} · {report.hulajnoga.kodQr} ·{' '}
          {categoryLabel(report.kategoria)}
        </p>
      </div>
      <dl className="bg-surface rounded-card text-body-ui flex w-full flex-col gap-3 p-4">
        <div className="flex items-center justify-between">
          <dt className="text-muted">Priorytet</dt>
          <dd>
            <PriorityBadge priority={report.priorytet} />
          </dd>
        </div>
        <div className="flex items-center justify-between">
          <dt className="text-muted">Status</dt>
          <dd>
            <ReportStatusBadge status={report.status} />
          </dd>
        </div>
      </dl>
      {report.niezdatna && (
        <p className="text-body-ui text-muted">
          Pojazd został oznaczony jako niezdatny do jazdy i zniknie z mapy.
        </p>
      )}
      {photoFailed && (
        <p role="alert" className="bg-warning-bg text-warning-fg text-body-ui rounded-btn p-3">
          Zgłoszenie zapisano, ale nie udało się dodać zdjęcia.
        </p>
      )}
      <div className="flex w-full flex-col gap-3">
        <Button as={Link} to="/app/zgloszenia" fullWidth>
          Moje zgłoszenia
        </Button>
        <Button as={Link} to="/app" variant="outline" fullWidth>
          Wróć do mapy
        </Button>
      </div>
    </div>
  )
}
