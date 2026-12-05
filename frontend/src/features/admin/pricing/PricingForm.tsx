import { zodResolver } from '@hookform/resolvers/zod'
import { Plus, Trash2 } from 'lucide-react'
import { useFieldArray, useForm, useWatch } from 'react-hook-form'
import { useSavePricing } from '../../../api/admin/pricing'
import type { AdminPricing } from '../../../api/admin/pricing'
import { ApiError } from '../../../api/client'
import { Button, Checkbox, Field, SelectField, TextareaField } from '../../../components/ui'
import {
  MAX_FEATURES,
  PRICING_TYPES,
  PRICING_TYPE_LABEL,
  pricingFormDefaults,
  pricingFormSchema,
  toPricingBody,
} from './pricingSchema'
import type { PricingFormValues } from './pricingSchema'

/** Form fields that the server can report in `pola` (`cechy` is an array and reports only as a whole). */
const SERVER_FIELDS = [
  'nazwa',
  'typ',
  'cena',
  'oplataOdblokowanie',
  'minuty',
  'waznoscDni',
  'opis',
  'wyrozniony',
] as const

const ROW_INPUT =
  'h-11 w-full rounded-btn border border-line bg-white px-3 text-body-ui text-ink placeholder:text-muted focus-visible:border-brand aria-[invalid=true]:border-danger-fg'

type PricingFormProps = {
  /** The entry being edited; `undefined` creates a new tariff. */
  entry?: AdminPricing
  onDone: () => void
}

/**
 * Create / edit tariff (`POST` / `PUT /api/admin/pricing`). Validation runs in the browser first; server field errors
 * (`pola`) land on their fields, anything else is shown as a banner.
 */
export function PricingForm({ entry, onDone }: PricingFormProps) {
  const save = useSavePricing()
  const {
    register,
    handleSubmit,
    control,
    setError,
    formState: { errors },
  } = useForm<PricingFormValues>({
    resolver: zodResolver(pricingFormSchema),
    defaultValues: pricingFormDefaults(entry),
  })
  const features = useFieldArray({ control, name: 'cechy' })
  const typ = useWatch({ control, name: 'typ' })
  // Not in the form: a full update must send them back, or they would reset to the API defaults.
  const kept = { aktywny: entry?.aktywny ?? true, kolejnosc: entry?.kolejnosc ?? 0 }

  const onSubmit = (values: PricingFormValues) => {
    save.mutate(
      { id: entry?.id, body: toPricingBody(values, kept) },
      {
        onSuccess: onDone,
        onError: (error) => {
          if (!(error instanceof ApiError)) return
          for (const field of SERVER_FIELDS) {
            const message = error.pola[field]
            if (message) setError(field, { type: 'server', message })
          }
        },
      },
    )
  }

  const error = save.error
  const fieldErrors = error instanceof ApiError && SERVER_FIELDS.some((f) => error.pola[f])
  const banner = error && !fieldErrors ? error.message : undefined

  return (
    <form onSubmit={handleSubmit(onSubmit)} noValidate className="flex flex-col gap-4">
      {banner && (
        <p role="alert" className="rounded-btn bg-danger-bg text-body-ui text-danger-fg px-4 py-3">
          {banner}
        </p>
      )}

      <Field label="Nazwa taryfy" error={errors.nazwa?.message} {...register('nazwa')} />

      <SelectField label="Typ taryfy" error={errors.typ?.message} {...register('typ')}>
        {PRICING_TYPES.map((value) => (
          <option key={value} value={value}>
            {PRICING_TYPE_LABEL[value]}
          </option>
        ))}
      </SelectField>

      <div className="grid gap-4 sm:grid-cols-2">
        <Field
          label={typ === 'minutowy' ? 'Cena za minutę (zł)' : 'Cena (zł)'}
          inputMode="decimal"
          error={errors.cena?.message}
          {...register('cena')}
        />
        <Field
          label="Opłata za odblokowanie (zł)"
          inputMode="decimal"
          error={errors.oplataOdblokowanie?.message}
          {...register('oplataOdblokowanie')}
        />
      </div>

      {typ !== 'minutowy' && (
        <div className="grid gap-4 sm:grid-cols-2">
          {typ === 'pakiet' && (
            <Field
              label="Liczba minut"
              inputMode="numeric"
              error={errors.minuty?.message}
              {...register('minuty')}
            />
          )}
          <Field
            label="Ważność (dni)"
            inputMode="numeric"
            error={errors.waznoscDni?.message}
            {...register('waznoscDni')}
          />
        </div>
      )}

      <TextareaField
        label="Opis (opcjonalnie)"
        rows={2}
        error={errors.opis?.message}
        {...register('opis')}
      />

      <fieldset className="flex flex-col gap-2">
        <legend className="text-label text-ink mb-1.5">
          Cechy na liście (maks. {MAX_FEATURES})
        </legend>
        {features.fields.map((field, index) => {
          const message = errors.cechy?.[index]?.tekst?.message
          return (
            <div key={field.id} className="flex items-start gap-2">
              <div className="flex min-w-0 flex-1 flex-col gap-1">
                <input
                  aria-label={`Cecha ${index + 1}`}
                  aria-invalid={message ? true : undefined}
                  className={ROW_INPUT}
                  {...register(`cechy.${index}.tekst`)}
                />
                {message && (
                  <p role="alert" className="text-label text-danger-fg">
                    {message}
                  </p>
                )}
              </div>
              <button
                type="button"
                aria-label={`Usuń cechę ${index + 1}`}
                onClick={() => features.remove(index)}
                className="text-muted hover:text-ink rounded-btn flex size-11 shrink-0 items-center justify-center"
              >
                <Trash2 aria-hidden size={18} />
              </button>
            </div>
          )
        })}
        <Button
          variant="outline"
          size="sm"
          className="self-start"
          disabled={features.fields.length >= MAX_FEATURES}
          onClick={() => features.append({ tekst: '' })}
        >
          <Plus aria-hidden size={16} />
          Dodaj cechę
        </Button>
      </fieldset>

      <div className="flex flex-col gap-1">
        <Checkbox label="Wyróżnij taryfę" {...register('wyrozniony')} />
        <p className="text-label text-muted pl-6">
          Wyróżnioną może być tylko jedna taryfa – zapis zdejmuje wyróżnienie z pozostałych.
        </p>
      </div>

      <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <Button variant="outline" onClick={onDone}>
          Anuluj
        </Button>
        <Button type="submit" loading={save.isPending}>
          Zapisz taryfę
        </Button>
      </div>
    </form>
  )
}
