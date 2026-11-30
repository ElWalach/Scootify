import type { Scooter, Zone } from './types'

/** Demo data for the `/mapa` placeholder and tests (mirrors docs/api.md shapes). */
const model = { id: 1, producent: 'Xiaomi', nazwa: 'Mi 4 Pro', maxPredkosc: 25 }
const strefa = { id: 1, nazwa: 'Rynek', typ: 'parkowanie' } as const

export const fixtureScooters: Scooter[] = [
  {
    id: 1,
    kodQr: 'SC-0427',
    status: 'dostepna',
    bateria: 82,
    szerokosc: 50.0619,
    dlugosc: 19.9368,
    zasiegKm: 24,
    model,
    strefa,
  },
  {
    id: 2,
    kodQr: 'SC-0428',
    status: 'dostepna',
    bateria: 12,
    szerokosc: 50.0601,
    dlugosc: 19.9402,
    zasiegKm: 4,
    model,
    strefa,
  },
  {
    id: 3,
    kodQr: 'SC-0429',
    status: 'do_naladowania',
    bateria: 35,
    szerokosc: 50.0634,
    dlugosc: 19.9391,
    zasiegKm: 10,
    model,
    strefa,
  },
  {
    id: 4,
    kodQr: 'SC-0430',
    status: 'w_serwisie',
    bateria: 60,
    szerokosc: 50.0588,
    dlugosc: 19.9349,
    zasiegKm: 18,
    model,
    strefa,
  },
  {
    id: 5,
    kodQr: 'SC-0431',
    status: 'w_uzyciu',
    bateria: 70,
    szerokosc: 50.0645,
    dlugosc: 19.9335,
    zasiegKm: 21,
    model,
    strefa,
  },
  {
    id: 6,
    kodQr: 'SC-0432',
    status: 'zarezerwowana',
    bateria: 90,
    szerokosc: 50.0612,
    dlugosc: 19.9425,
    zasiegKm: 27,
    model,
    strefa,
  },
]

export const fixtureZones: Zone[] = [
  {
    id: 1,
    nazwa: 'Rynek Główny',
    typ: 'parkowanie',
    wielokat: [
      [50.0635, 19.934],
      [50.0635, 19.941],
      [50.0595, 19.941],
      [50.0595, 19.934],
    ],
  },
]
