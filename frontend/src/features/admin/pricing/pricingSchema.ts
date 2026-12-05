import { z } from 'zod'
import type { AdminPricing, PricingBody } from '../../../api/admin/pricing'
import type { PricingType } from '../../../api/types'

/** Mirrors the rules of `/api/admin/pricing` (docs/api.md). Inputs are kept as typed strings until submit. */

export const PRICING_TYPES = ['minutowy', 'pakiet', 'abonament'] as const satisfies PricingType[]

export const PRICING_TYPE_LABEL: Record<PricingType, string> = {
  minutowy: 'Za minutę',
  pakiet: 'Pakiet minut',
  abonament: 'Abonament',
}

export const MAX_FEATURES = 10
const MAX_MONEY = 10_000
const MAX_MINUTES = 100_000
const MAX_VALIDITY_DAYS = 3_650

/** Polish (`12,5`) or dot decimal with at most 2 places → number, otherwise `null`. Range is checked by the schema. */
export function parseMoney(text: string): number | null {
  const normalised = text.trim().replace(',', '.')
  return /^\d+(\.\d{1,2})?$/.test(normalised) ? Number(normalised) : null
}

/** Whole non-negative number, otherwise `null`. */
function parseWhole(text: string): number | null {
  const trimmed = text.trim()
  return /^\d+$/.test(trimmed) ? Number(trimmed) : null
}

const MONEY_MESSAGE = 'Podaj kwotę od 0 do 10 000 zł, z najwyżej 2 miejscami po przecinku.'

export const pricingFormSchema = z
  .object({
    nazwa: z
      .string()
      .trim()
      .min(1, 'Podaj nazwę taryfy.')
      .max(80, 'Nazwa może mieć najwyżej 80 znaków.'),
    typ: z.enum(PRICING_TYPES, { error: 'Wybierz typ taryfy.' }),
    cena: z.string(),
    oplataOdblokowanie: z.string(),
    minuty: z.string(),
    waznoscDni: z.string(),
    opis: z.string().trim().max(500, 'Opis może mieć najwyżej 500 znaków.'),
    cechy: z.array(
      z.object({
        tekst: z.string().trim().max(120, 'Cecha może mieć najwyżej 120 znaków.'),
      }),
    ),
    wyrozniony: z.boolean(),
  })
  .superRefine((values, ctx) => {
    const cena = parseMoney(values.cena)
    if (cena === null || cena > MAX_MONEY) {
      ctx.addIssue({ code: 'custom', path: ['cena'], message: MONEY_MESSAGE })
    }

    if (values.oplataOdblokowanie.trim() !== '') {
      const oplata = parseMoney(values.oplataOdblokowanie)
      if (oplata === null || oplata > MAX_MONEY) {
        ctx.addIssue({ code: 'custom', path: ['oplataOdblokowanie'], message: MONEY_MESSAGE })
      }
    }

    if (values.typ === 'pakiet') {
      const minuty = parseWhole(values.minuty)
      if (minuty === null || minuty < 1 || minuty > MAX_MINUTES) {
        ctx.addIssue({
          code: 'custom',
          path: ['minuty'],
          message: 'Podaj liczbę minut od 1 do 100 000.',
        })
      }
    }

    if (values.typ !== 'minutowy') {
      const dni = parseWhole(values.waznoscDni)
      if (dni === null || dni < 1 || dni > MAX_VALIDITY_DAYS) {
        ctx.addIssue({
          code: 'custom',
          path: ['waznoscDni'],
          message: 'Podaj ważność od 1 do 3650 dni.',
        })
      }
    }
  })

export type PricingFormValues = z.infer<typeof pricingFormSchema>

/** Two decimals with a comma, as Polish users type them: `0.5` → `"0,50"`. */
const decimal = (value: number) => value.toFixed(2).replace('.', ',')

/** Initial form state: blank for a new tariff, the entry's values when editing. */
export function pricingFormDefaults(entry?: AdminPricing): PricingFormValues {
  return {
    nazwa: entry?.nazwa ?? '',
    typ: entry?.typ ?? 'minutowy',
    cena: entry ? decimal(entry.cena) : '',
    oplataOdblokowanie: entry ? decimal(entry.oplataOdblokowanie) : '0,00',
    minuty: entry?.minuty?.toString() ?? '',
    waznoscDni: entry?.waznoscDni?.toString() ?? '',
    opis: entry?.opis ?? '',
    cechy: (entry?.cechy ?? []).map((tekst) => ({ tekst })),
    wyrozniony: entry?.wyrozniony ?? false,
  }
}

/**
 * Validated form → `PUT`/`POST` body. Fields that do not apply to the type become `null` (`minuty` unless `pakiet`,
 * `waznoscDni` for `minutowy`); blank rows and the blank description are dropped. `aktywny` and `kolejnosc` are not in
 * the form, so the caller passes the entry's current values: a full update would otherwise reset them to the defaults.
 */
export function toPricingBody(
  values: PricingFormValues,
  kept: { aktywny: boolean; kolejnosc: number },
): PricingBody {
  return {
    nazwa: values.nazwa.trim(),
    typ: values.typ,
    cena: parseMoney(values.cena) ?? 0,
    oplataOdblokowanie: parseMoney(values.oplataOdblokowanie) ?? 0,
    minuty: values.typ === 'pakiet' ? (parseWhole(values.minuty) ?? null) : null,
    waznoscDni: values.typ === 'minutowy' ? null : (parseWhole(values.waznoscDni) ?? null),
    opis: values.opis.trim() || null,
    cechy: values.cechy.map((row) => row.tekst.trim()).filter((tekst) => tekst !== ''),
    wyrozniony: values.wyrozniony,
    aktywny: kept.aktywny,
    kolejnosc: kept.kolejnosc,
  }
}
