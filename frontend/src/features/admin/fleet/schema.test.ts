import { describe, expect, it } from 'vitest'
import { buildScooterSchema, toScooterInput, todayIso } from './schema'

const valid = {
  kodQr: 'SC-0042',
  modelId: 1,
  numerSeryjny: 'XM-2024-0042',
  dataZakupu: '2026-05-01',
  strefaId: 1,
  bateria: 80,
  szerokosc: 50.06,
  dlugosc: 19.93,
  status: 'dostepna' as const,
}
const TODAY = () => '2026-12-05'
const createSchema = buildScooterSchema(false, TODAY)
const editSchema = buildScooterSchema(true, TODAY)

const issuesOf = (schema: typeof createSchema, input: unknown) => {
  const result = schema.safeParse(input)
  return result.success
    ? {}
    : Object.fromEntries(result.error.issues.map((i) => [i.path[0], i.message]))
}

describe('scooter form schema', () => {
  it('accepts a complete scooter', () => {
    expect(createSchema.safeParse(valid).success).toBe(true)
  })

  it('allows an empty code on create (auto-generated) but requires one on edit', () => {
    expect(createSchema.safeParse({ ...valid, kodQr: '' }).success).toBe(true)
    expect(issuesOf(editSchema, { ...valid, kodQr: '' })).toEqual({ kodQr: 'Podaj kod hulajnogi.' })
  })

  it('checks the code pattern and length', () => {
    expect(issuesOf(createSchema, { ...valid, kodQr: 'SC 42' }).kodQr).toMatch(/^Kod:/)
    expect(issuesOf(createSchema, { ...valid, kodQr: 'A'.repeat(33) }).kodQr).toMatch(/^Kod:/)
  })

  it('reports missing selects and non-numeric coordinates in Polish', () => {
    expect(issuesOf(createSchema, { ...valid, modelId: Number.NaN, strefaId: 0 })).toMatchObject({
      modelId: 'Wybierz model.',
      strefaId: 'Wybierz strefę.',
    })
    expect(issuesOf(createSchema, { ...valid, szerokosc: Number.NaN }).szerokosc).toBe(
      'Podaj szerokość geograficzną.',
    )
  })

  it('rejects a purchase date in the future and malformed dates', () => {
    expect(issuesOf(createSchema, { ...valid, dataZakupu: '2026-12-06' }).dataZakupu).toBe(
      'Data zakupu nie może być z przyszłości.',
    )
    expect(issuesOf(createSchema, { ...valid, dataZakupu: '05.05.2026' }).dataZakupu).toBe(
      'Podaj datę zakupu.',
    )
  })

  it('keeps battery in 0–100 and coordinates in range', () => {
    expect(issuesOf(createSchema, { ...valid, bateria: 101 }).bateria).toMatch(/0 do 100/)
    expect(issuesOf(createSchema, { ...valid, szerokosc: 91 }).szerokosc).toBe(
      'Współrzędne poza zakresem.',
    )
    expect(issuesOf(createSchema, { ...valid, dlugosc: -180.5 }).dlugosc).toBe(
      'Współrzędne poza zakresem.',
    )
  })

  it('limits the serial number to 64 characters', () => {
    expect(issuesOf(createSchema, { ...valid, numerSeryjny: 'x'.repeat(65) }).numerSeryjny).toMatch(
      /64/,
    )
  })
})

describe('toScooterInput', () => {
  it('drops an empty code and sends the given status', () => {
    const input = toScooterInput({ ...valid, kodQr: '' }, 'w_serwisie')
    expect(input).toEqual({ ...valid, kodQr: undefined, status: 'w_serwisie' })
  })
})

describe('todayIso', () => {
  it('formats the local calendar day', () => {
    expect(todayIso(new Date(2026, 0, 5, 23, 30))).toBe('2026-01-05')
  })
})
