import { z } from 'zod'
import type { AdminScooterInput } from '../../../api/admin/fleet'
import type { ScooterStatus } from '../../../components/ui'

/** Mirrors the backend rules of `POST`/`PUT /api/admin/scooters` (docs/api.md). */
export const KOD_QR_PATTERN = /^[A-Za-z0-9_-]{1,32}$/
const KOD_QR_MESSAGE = 'Kod: litery, cyfry, „-” lub „_”, najwyżej 32 znaki.'
const DATE_PATTERN = /^\d{4}-\d{2}-\d{2}$/
const COORD_MESSAGE = 'Współrzędne poza zakresem.'
const STATUS_VALUES = [
  'dostepna',
  'zarezerwowana',
  'w_uzyciu',
  'do_naladowania',
  'w_serwisie',
] as const satisfies readonly ScooterStatus[]

/** Local calendar day as `yyyy-MM-dd`, the format of `dataZakupu`. */
export function todayIso(now: Date = new Date()): string {
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`
}

/** `isEdit` makes the code required (the backend keeps the current one only when it is omitted). */
export function buildScooterSchema(isEdit: boolean, today: () => string = todayIso) {
  return z.object({
    kodQr: z
      .string()
      .trim()
      .superRefine((value, ctx) => {
        if (value === '' && isEdit) {
          ctx.addIssue({ code: 'custom', message: 'Podaj kod hulajnogi.' })
        } else if (value !== '' && !KOD_QR_PATTERN.test(value)) {
          ctx.addIssue({ code: 'custom', message: KOD_QR_MESSAGE })
        }
      }),
    modelId: z.number({ error: 'Wybierz model.' }).int().positive('Wybierz model.'),
    numerSeryjny: z
      .string()
      .trim()
      .min(1, 'Podaj numer seryjny.')
      .max(64, 'Numer seryjny może mieć najwyżej 64 znaki.'),
    dataZakupu: z
      .string()
      .regex(DATE_PATTERN, 'Podaj datę zakupu.')
      .refine((value) => value <= today(), 'Data zakupu nie może być z przyszłości.'),
    strefaId: z.number({ error: 'Wybierz strefę.' }).int().positive('Wybierz strefę.'),
    bateria: z
      .number({ error: 'Podaj poziom baterii.' })
      .int('Bateria: liczba całkowita.')
      .min(0, 'Bateria: od 0 do 100 %.')
      .max(100, 'Bateria: od 0 do 100 %.'),
    szerokosc: z
      .number({ error: 'Podaj szerokość geograficzną.' })
      .min(-90, COORD_MESSAGE)
      .max(90, COORD_MESSAGE),
    dlugosc: z
      .number({ error: 'Podaj długość geograficzną.' })
      .min(-180, COORD_MESSAGE)
      .max(180, COORD_MESSAGE),
    status: z.enum(STATUS_VALUES, { error: 'Wybierz status.' }),
  })
}

export type ScooterFormValues = z.infer<ReturnType<typeof buildScooterSchema>>

/** Request body: `status` is the stored one when editing (status changes go through PATCH). */
export function toScooterInput(
  values: ScooterFormValues,
  status: ScooterStatus,
): AdminScooterInput {
  return {
    kodQr: values.kodQr || undefined,
    modelId: values.modelId,
    numerSeryjny: values.numerSeryjny,
    dataZakupu: values.dataZakupu,
    strefaId: values.strefaId,
    bateria: values.bateria,
    szerokosc: values.szerokosc,
    dlugosc: values.dlugosc,
    status,
  }
}
