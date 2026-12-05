import { describe, expect, it } from 'vitest'
import type { AdminPricing } from '../../../api/admin/pricing'
import { adminPricingFixtures } from '../../../test/fixtures/admin/pricing'
import { parseMoney, pricingFormDefaults, pricingFormSchema, toPricingBody } from './pricingSchema'
import type { PricingFormValues } from './pricingSchema'

const base: PricingFormValues = {
  nazwa: 'Na minutę',
  typ: 'minutowy',
  cena: '0,59',
  oplataOdblokowanie: '2,99',
  minuty: '',
  waznoscDni: '',
  opis: '',
  cechy: [{ tekst: 'Bez zobowiązań' }],
  wyrozniony: false,
}

const pakiet: PricingFormValues = {
  ...base,
  nazwa: 'Pakiet 60 min',
  typ: 'pakiet',
  cena: '29,99',
  oplataOdblokowanie: '',
  minuty: '60',
  waznoscDni: '30',
}

/** Issue paths reported by the schema for the given values. */
const issuePaths = (values: PricingFormValues) => {
  const result = pricingFormSchema.safeParse(values)
  return result.success ? [] : result.error.issues.map((issue) => issue.path.join('.'))
}

describe('parseMoney', () => {
  it.each([
    ['0,59', 0.59],
    ['29.99', 29.99],
    [' 10 ', 10],
    ['0', 0],
  ])('reads %s as %s', (text, value) => {
    expect(parseMoney(text)).toBe(value)
  })

  it.each(['', '1,234', '1,2,3', '-1', '1e3', 'abc', '12,'])('rejects %j', (text) => {
    expect(parseMoney(text)).toBeNull()
  })
})

describe('pricingFormSchema', () => {
  it('accepts a valid minute tariff and a package', () => {
    expect(pricingFormSchema.safeParse(base).success).toBe(true)
    expect(pricingFormSchema.safeParse(pakiet).success).toBe(true)
  })

  it('requires a name of 1–80 characters after trimming', () => {
    expect(issuePaths({ ...base, nazwa: '   ' })).toEqual(['nazwa'])
    expect(issuePaths({ ...base, nazwa: 'a'.repeat(81) })).toEqual(['nazwa'])
  })

  it('caps the price at 10 000 with at most two decimal places', () => {
    expect(issuePaths({ ...base, cena: '' })).toEqual(['cena'])
    expect(issuePaths({ ...base, cena: '10000,01' })).toEqual(['cena'])
    expect(issuePaths({ ...base, cena: '0,501' })).toEqual(['cena'])
    expect(issuePaths({ ...base, cena: '10000' })).toEqual([])
  })

  it('checks the unlock fee only when it is filled in', () => {
    expect(issuePaths({ ...base, oplataOdblokowanie: '' })).toEqual([])
    expect(issuePaths({ ...base, oplataOdblokowanie: '-1' })).toEqual(['oplataOdblokowanie'])
  })

  it('requires minutes for a package and ignores them for other types', () => {
    expect(issuePaths({ ...pakiet, minuty: '' })).toEqual(['minuty'])
    expect(issuePaths({ ...pakiet, minuty: '0' })).toEqual(['minuty'])
    expect(issuePaths({ ...pakiet, minuty: '100001' })).toEqual(['minuty'])
    expect(issuePaths({ ...base, minuty: '' })).toEqual([])
  })

  it('requires validity in days for a package or subscription, not for a minute tariff', () => {
    expect(issuePaths({ ...pakiet, waznoscDni: '' })).toEqual(['waznoscDni'])
    expect(issuePaths({ ...pakiet, waznoscDni: '3651' })).toEqual(['waznoscDni'])
    expect(issuePaths({ ...base, typ: 'abonament', waznoscDni: '30' })).toEqual([])
    expect(issuePaths({ ...base, typ: 'abonament', waznoscDni: '' })).toEqual(['waznoscDni'])
    expect(issuePaths({ ...base, waznoscDni: '' })).toEqual([])
  })

  it('limits the description to 500 characters and each feature to 120', () => {
    expect(issuePaths({ ...base, opis: 'x'.repeat(501) })).toEqual(['opis'])
    expect(issuePaths({ ...base, cechy: [{ tekst: 'x'.repeat(121) }] })).toEqual(['cechy.0.tekst'])
  })
})

describe('toPricingBody', () => {
  const kept = { aktywny: false, kolejnosc: 4 }

  it('keeps the entry-only fields and parses the money with a dot', () => {
    expect(toPricingBody(base, kept)).toEqual({
      nazwa: 'Na minutę',
      typ: 'minutowy',
      cena: 0.59,
      oplataOdblokowanie: 2.99,
      minuty: null,
      waznoscDni: null,
      opis: null,
      cechy: ['Bez zobowiązań'],
      wyrozniony: false,
      aktywny: false,
      kolejnosc: 4,
    })
  })

  it('sends minutes only for a package and validity only for package or subscription', () => {
    expect(toPricingBody(pakiet, kept)).toMatchObject({
      typ: 'pakiet',
      cena: 29.99,
      oplataOdblokowanie: 0,
      minuty: 60,
      waznoscDni: 30,
    })
    expect(toPricingBody({ ...pakiet, typ: 'abonament', minuty: '60' }, kept)).toMatchObject({
      minuty: null,
      waznoscDni: 30,
    })
    expect(toPricingBody({ ...pakiet, typ: 'minutowy' }, kept)).toMatchObject({
      minuty: null,
      waznoscDni: null,
    })
  })

  it('turns a blank description and blank feature rows into null and nothing', () => {
    const body = toPricingBody(
      { ...base, opis: '   ', cechy: [{ tekst: ' A ' }, { tekst: '' }, { tekst: '  ' }] },
      kept,
    )
    expect(body.opis).toBeNull()
    expect(body.cechy).toEqual(['A'])
  })

  it('round-trips an existing entry through the form defaults', () => {
    const entry: AdminPricing = adminPricingFixtures[1]
    const defaults = pricingFormDefaults(entry)
    expect(defaults).toMatchObject({ cena: '29,99', minuty: '60', waznoscDni: '30', typ: 'pakiet' })
    expect(toPricingBody(defaults, { aktywny: entry.aktywny, kolejnosc: entry.kolejnosc })).toEqual(
      {
        nazwa: entry.nazwa,
        typ: entry.typ,
        cena: entry.cena,
        oplataOdblokowanie: entry.oplataOdblokowanie,
        minuty: entry.minuty,
        waznoscDni: entry.waznoscDni,
        opis: entry.opis,
        cechy: entry.cechy,
        wyrozniony: entry.wyrozniony,
        aktywny: entry.aktywny,
        kolejnosc: entry.kolejnosc,
      },
    )
  })

  it('starts a new tariff blank with the minute type', () => {
    expect(pricingFormDefaults()).toMatchObject({
      nazwa: '',
      typ: 'minutowy',
      cena: '',
      wyrozniony: false,
    })
  })
})
