import { describe, expect, it } from 'vitest'
import {
  formatDistance,
  mapsDirectionsUrl,
  matchesMapFilter,
  servicePinVariant,
  startTarget,
  taskPoint,
  taskSubtitle,
  taskTitle,
  vehiclesLabel,
} from './display'
import {
  serviceMapScooterFixture,
  serviceTaskFixture,
  taskScooterFixture,
} from '../../../test/fixtures/service/tasks'

describe('vehiclesLabel', () => {
  it('uses the Polish plural forms', () => {
    expect(vehiclesLabel(1)).toBe('1 pojazd')
    expect(vehiclesLabel(2)).toBe('2 pojazdy')
    expect(vehiclesLabel(4)).toBe('4 pojazdy')
    expect(vehiclesLabel(5)).toBe('5 pojazdów')
    expect(vehiclesLabel(12)).toBe('12 pojazdów')
    expect(vehiclesLabel(22)).toBe('22 pojazdy')
  })
})

describe('taskTitle / taskSubtitle', () => {
  it('names the task by its type and data', () => {
    expect(taskTitle(serviceTaskFixture({ typ: 'bateria' }))).toBe('Bateria 4% — wymiana')
    expect(
      taskTitle(
        serviceTaskFixture({
          typ: 'naprawa',
          hulajnoga: null,
          zgloszenie: { id: 7, kategoria: 'hamulec' },
        }),
      ),
    ).toBe('Uszkodzony hamulec')
    expect(taskTitle(serviceTaskFixture({ typ: 'poza_strefa' }))).toBe('Pojazd poza strefą')
    expect(taskTitle(serviceTaskFixture({ typ: 'przeglad' }))).toBe('Przegląd hulajnogi')
    expect(
      taskTitle(
        serviceTaskFixture({
          typ: 'relokacja',
          hulajnoga: null,
          hulajnogi: [
            { hulajnoga: taskScooterFixture(), status: 'do_pobrania' },
            { hulajnoga: taskScooterFixture({ id: 4 }), status: 'w_vanie' },
            { hulajnoga: taskScooterFixture({ id: 5 }), status: 'dostarczona' },
          ],
        }),
      ),
    ).toBe('Relokacja 3 pojazdy')
  })

  it('shows the scooter code, or the target zone of a relocation', () => {
    expect(taskSubtitle(serviceTaskFixture())).toBe('SC-0203')
    expect(
      taskSubtitle(
        serviceTaskFixture({
          typ: 'relokacja',
          hulajnoga: null,
          strefaDocelowa: { id: 4, nazwa: 'Rynek Główny' },
        }),
      ),
    ).toBe('→ Rynek Główny')
    expect(taskSubtitle(serviceTaskFixture({ typ: 'relokacja', hulajnoga: null }))).toBeNull()
  })
})

describe('formatDistance', () => {
  it('uses metres below a kilometre and kilometres with one decimal above', () => {
    expect(formatDistance(350)).toBe('350 m')
    expect(formatDistance(999.4)).toBe('999 m')
    expect(formatDistance(1200)).toBe('1,2\u00a0km')
    expect(formatDistance(2400)).toBe('2,4\u00a0km')
  })

  it('is empty without a distance', () => {
    expect(formatDistance(null)).toBeNull()
  })
})

describe('startTarget', () => {
  it('opens the screen of the task type after start', () => {
    expect(startTarget(serviceTaskFixture({ id: 12, typ: 'bateria' }))).toBe(
      '/serwis/skanuj?zadanie=12',
    )
    expect(
      startTarget(
        serviceTaskFixture({ id: 11, typ: 'naprawa', zgloszenie: { id: 7, kategoria: 'hamulec' } }),
      ),
    ).toBe('/serwis/naprawy/7')
    expect(startTarget(serviceTaskFixture({ id: 14, typ: 'relokacja', hulajnoga: null }))).toBe(
      '/serwis/relokacja/14',
    )
  })

  it('keeps the serwisant on the page for types without a screen yet', () => {
    expect(startTarget(serviceTaskFixture({ typ: 'poza_strefa' }))).toBeNull()
    expect(startTarget(serviceTaskFixture({ typ: 'przeglad' }))).toBeNull()
  })
})

describe('taskPoint / mapsDirectionsUrl', () => {
  it('navigates to the scooter, or to the first relocation vehicle not delivered yet', () => {
    expect(taskPoint(serviceTaskFixture())).toEqual({ lat: 50.0655, lng: 19.9405 })

    const relocation = serviceTaskFixture({
      typ: 'relokacja',
      hulajnoga: null,
      hulajnogi: [
        {
          hulajnoga: taskScooterFixture({ id: 1, szerokosc: 50.1, dlugosc: 19.1 }),
          status: 'dostarczona',
        },
        {
          hulajnoga: taskScooterFixture({ id: 2, szerokosc: 50.2, dlugosc: 19.2 }),
          status: 'w_vanie',
        },
      ],
    })
    expect(taskPoint(relocation)).toEqual({ lat: 50.2, lng: 19.2 })
    expect(taskPoint(serviceTaskFixture({ typ: 'relokacja', hulajnoga: null }))).toBeNull()
  })

  it('builds the Google Maps directions link', () => {
    expect(mapsDirectionsUrl({ lat: 50.0701, lng: 19.9302 })).toBe(
      'https://www.google.com/maps/dir/?api=1&destination=50.0701,19.9302',
    )
  })
})

describe('matchesMapFilter', () => {
  const low = serviceMapScooterFixture({ bateria: 14, powod: 'bateria' })
  const fault = serviceMapScooterFixture({ id: 9, bateria: 70, powod: 'usterka' })

  it('filters the battery chip by the scooter level and the others by reason', () => {
    expect(matchesMapFilter(low, 'bateria')).toBe(true)
    expect(matchesMapFilter(fault, 'bateria')).toBe(false)
    expect(matchesMapFilter(fault, 'usterki')).toBe(true)
    expect(matchesMapFilter(low, 'usterki')).toBe(false)
    expect(matchesMapFilter(serviceMapScooterFixture({ powod: 'poza_strefa' }), 'pozaStrefa')).toBe(
      true,
    )
    expect(matchesMapFilter(serviceMapScooterFixture({ powod: 'relokacja' }), 'relokacja')).toBe(
      true,
    )
    expect(matchesMapFilter(serviceMapScooterFixture({ powod: 'relokacja' }), 'pozaStrefa')).toBe(
      false,
    )
  })

  it('gives each reason its pin', () => {
    expect(servicePinVariant(fault)).toBe('fault')
    expect(servicePinVariant(low)).toBe('lowBattery')
    expect(servicePinVariant(serviceMapScooterFixture({ powod: 'relokacja' }))).toBe('inUse')
    expect(servicePinVariant(serviceMapScooterFixture({ powod: 'poza_strefa' }))).toBe('available')
  })
})
