import { http, HttpResponse } from 'msw'
import type {
  ServiceMap,
  ServiceMapScooter,
  ServiceSummary,
  ServiceTask,
  ServiceTaskScooter,
  ServiceTaskStatus,
  ServiceTaskType,
} from '../../../api/service/tasks'
import { pageOf } from '../catalog'

/** Scooter embedded in a task (docs/api.md "ServiceTask"). */
export const taskScooterFixture = (over: Partial<ServiceTaskScooter> = {}): ServiceTaskScooter => ({
  id: 3,
  kodQr: 'SC-0203',
  bateria: 4,
  szerokosc: 50.0655,
  dlugosc: 19.9405,
  status: 'do_naladowania',
  ...over,
})

/** Task with the fields of the default happy path; override what a test needs. */
export const serviceTaskFixture = (over: Partial<ServiceTask> = {}): ServiceTask => ({
  id: 12,
  typ: 'bateria',
  priorytet: 'pilne',
  status: 'otwarte',
  hulajnoga: taskScooterFixture(),
  hulajnogi: [],
  zgloszenie: null,
  strefaDocelowa: null,
  przypisany: null,
  odleglosc: 1200,
  notatka: 'Niski poziom baterii (4%)',
  utworzono: '2026-12-05T08:10:00',
  wykonano: null,
  ...over,
})

/**
 * Open and finished tasks in the order of `GET /api/service/tasks`: priority, then distance.
 * The first open task (id 11, naprawa) is the "Najbliższe zadanie" on the map.
 */
export const serviceTasksFixture: ServiceTask[] = [
  serviceTaskFixture({
    id: 11,
    typ: 'naprawa',
    priorytet: 'pilne',
    hulajnoga: taskScooterFixture({
      id: 311,
      kodQr: 'SC-0311',
      bateria: 62,
      szerokosc: 50.0701,
      dlugosc: 19.9302,
      status: 'w_serwisie',
    }),
    zgloszenie: { id: 7, kategoria: 'hamulec' },
    odleglosc: 350,
    notatka: null,
    utworzono: '2026-12-05T07:55:00',
  }),
  serviceTaskFixture({ id: 12 }),
  serviceTaskFixture({
    id: 13,
    typ: 'poza_strefa',
    priorytet: 'wysoki',
    hulajnoga: taskScooterFixture({
      id: 125,
      kodQr: 'SC-0125',
      bateria: 71,
      szerokosc: 50.0478,
      dlugosc: 19.9621,
      status: 'dostepna',
    }),
    odleglosc: 1800,
    notatka: null,
  }),
  serviceTaskFixture({
    id: 14,
    typ: 'relokacja',
    priorytet: 'sredni',
    hulajnoga: null,
    hulajnogi: [
      { hulajnoga: taskScooterFixture({ id: 501, kodQr: 'SC-0501' }), status: 'do_pobrania' },
      { hulajnoga: taskScooterFixture({ id: 502, kodQr: 'SC-0502' }), status: 'do_pobrania' },
      { hulajnoga: taskScooterFixture({ id: 503, kodQr: 'SC-0503' }), status: 'w_vanie' },
    ],
    strefaDocelowa: { id: 4, nazwa: 'Rynek Główny' },
    odleglosc: 2400,
    notatka: null,
  }),
  serviceTaskFixture({
    id: 15,
    priorytet: 'sredni',
    hulajnoga: taskScooterFixture({ id: 872, kodQr: 'SC-0872', bateria: 18 }),
    odleglosc: 2900,
    notatka: 'Niski poziom baterii (18%)',
  }),
  serviceTaskFixture({
    id: 16,
    status: 'w_toku',
    priorytet: 'wysoki',
    hulajnoga: taskScooterFixture({ id: 640, kodQr: 'SC-0640', bateria: 9 }),
    przypisany: { id: 8, imieNazwisko: 'Adam Serwis' },
    odleglosc: null,
  }),
  serviceTaskFixture({
    id: 17,
    typ: 'przeglad',
    priorytet: 'niski',
    status: 'wykonane',
    hulajnoga: taskScooterFixture({ id: 500, kodQr: 'SC-0500', bateria: 88, status: 'dostepna' }),
    przypisany: { id: 8, imieNazwisko: 'Adam Serwis' },
    odleglosc: null,
    notatka: null,
    wykonano: '2026-12-05T09:10:00',
  }),
]

/** Numbers follow the Figma reference (service-01-ops-map.png, service-02-task-list.png). */
export const serviceSummaryFixture = (over: Partial<ServiceSummary> = {}): ServiceSummary => ({
  wykonaneDzis: 7,
  wszystkieDzis: 18,
  liczniki: { bateria: 14, usterki: 6, pozaStrefa: 3, relokacja: 2 },
  zmiana: { od: '14:00', do: '22:00', van: 'KR 4421' },
  ...over,
})

export const serviceMapScooterFixture = (
  over: Partial<ServiceMapScooter> = {},
): ServiceMapScooter => ({
  id: 3,
  kodQr: 'SC-0203',
  bateria: 4,
  szerokosc: 50.0655,
  dlugosc: 19.9405,
  status: 'do_naladowania',
  powod: 'bateria',
  ...over,
})

/** Scooters needing intervention: one per `powod` plus a low-battery scooter that is also out of zone. */
export const serviceMapFixture: ServiceMap = {
  hulajnogi: [
    serviceMapScooterFixture({
      id: 311,
      kodQr: 'SC-0311',
      bateria: 62,
      status: 'w_serwisie',
      powod: 'usterka',
      szerokosc: 50.0701,
      dlugosc: 19.9302,
    }),
    serviceMapScooterFixture(),
    serviceMapScooterFixture({
      id: 872,
      kodQr: 'SC-0872',
      bateria: 18,
      status: 'do_naladowania',
      powod: 'bateria',
      szerokosc: 50.0512,
      dlugosc: 19.9455,
    }),
    serviceMapScooterFixture({
      id: 125,
      kodQr: 'SC-0125',
      bateria: 71,
      status: 'dostepna',
      powod: 'poza_strefa',
      szerokosc: 50.0478,
      dlugosc: 19.9621,
    }),
    serviceMapScooterFixture({
      id: 501,
      kodQr: 'SC-0501',
      bateria: 55,
      status: 'dostepna',
      powod: 'relokacja',
      szerokosc: 50.0602,
      dlugosc: 19.9268,
    }),
  ],
  strefy: [
    {
      id: 1,
      nazwa: 'Centrum',
      typ: 'parkowanie',
      wielokat: [
        [50.058, 19.93],
        [50.058, 19.945],
        [50.067, 19.945],
        [50.067, 19.93],
      ],
    },
  ],
}

/** Happy-path handlers for "Service – tasks & map". Filters `GET /api/service/tasks` like the backend does. */
export const serviceTaskHandlers = [
  http.get('/api/service/tasks', ({ request }) => {
    const url = new URL(request.url)
    const status = url.searchParams.get('status')
    const typ = url.searchParams.get('typ') as ServiceTaskType | null
    const rows = serviceTasksFixture.filter((task) => {
      const statusOk = status
        ? task.status === status
        : task.status === 'otwarte' || task.status === 'w_toku'
      return statusOk && (!typ || task.typ === typ)
    })
    return HttpResponse.json(pageOf(rows))
  }),
  http.get('/api/service/summary', () => HttpResponse.json(serviceSummaryFixture())),
  http.get('/api/service/map', () => HttpResponse.json(serviceMapFixture)),
  http.post('/api/service/tasks/:id/start', ({ params }) => {
    const task = serviceTasksFixture.find((t) => t.id === Number(params.id))
    if (!task) {
      return HttpResponse.json(
        { blad: { kod: 'NIE_ZNALEZIONO', komunikat: 'Nie znaleziono zadania.', pola: {} } },
        { status: 404 },
      )
    }
    // The start moves an open task to `w_toku` and assigns it to the caller (a fixed serwisant here).
    return HttpResponse.json({
      ...task,
      status: 'w_toku' as ServiceTaskStatus,
      przypisany: { id: 8, imieNazwisko: 'Adam Serwis' },
    })
  }),
]
