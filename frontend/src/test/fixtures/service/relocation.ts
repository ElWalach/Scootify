import { http, HttpResponse } from 'msw'
import type {
  RelocationChecklistItem,
  RelocationVehicle,
  RelocationView,
} from '../../../api/service/relocation'
import type { ServiceTask } from '../../../api/service/tasks'
import { distanceMeters } from '../../../components/map/geo'
import { apiError } from '../auth'
import { serviceTaskFixture, taskScooterFixture } from './tasks'

/** Checklist copy as in docs/api.md "Service – relocation". */
export const relocationChecklistFixture: RelocationChecklistItem[] = [
  { klucz: 'nie_blokuje_chodnika', opis: 'Nie blokuje chodnika ani przejścia' },
  { klucz: 'stoi_pionowo', opis: 'Hulajnoga stoi pionowo' },
  { klucz: 'w_strefie', opis: 'GPS: pojazd w strefie docelowej' },
]

/** Target zone "Rynek Główny" (`[lat, lng]` ring around the centre). */
export const relocationZoneFixture = {
  id: 4,
  nazwa: 'Rynek Główny',
  wielokat: [
    [50.06, 19.934],
    [50.06, 19.94],
    [50.063, 19.94],
    [50.063, 19.934],
  ] as [number, number][],
  srodek: [50.0615, 19.937] as [number, number],
}

/** Relocation task 14 with three vehicles: delivered, in the van, waiting for pickup (service-05 reference). */
export const relocationTaskFixture = (over: Partial<ServiceTask> = {}): ServiceTask =>
  serviceTaskFixture({
    id: 14,
    typ: 'relokacja',
    priorytet: 'sredni',
    status: 'w_toku',
    hulajnoga: null,
    hulajnogi: [
      { hulajnoga: taskScooterFixture({ id: 555, kodQr: 'SC-0555' }), status: 'dostarczona' },
      { hulajnoga: taskScooterFixture({ id: 761, kodQr: 'SC-0761' }), status: 'w_vanie' },
      {
        hulajnoga: taskScooterFixture({
          id: 640,
          kodQr: 'SC-0640',
          szerokosc: 50.058,
          dlugosc: 19.93,
        }),
        status: 'do_pobrania',
      },
    ],
    strefaDocelowa: { id: 4, nazwa: 'Rynek Główny' },
    odleglosc: null,
    notatka: null,
    przypisany: { id: 8, imieNazwisko: 'Adam Serwis' },
    ...over,
  })

const vehicleOf = (view: RelocationView, scooterId: number): RelocationVehicle | undefined =>
  view.pojazdy.find((vehicle) => vehicle.hulajnoga.id === scooterId)

/** `RelocationView` of the happy path: one vehicle delivered, one in the van, one still to pick up. */
export const relocationViewFixture = (over: Partial<RelocationView> = {}): RelocationView => {
  const zadanie = relocationTaskFixture()
  return {
    zadanie,
    strefaDocelowa: relocationZoneFixture,
    pojazdy: [
      {
        hulajnoga: taskScooterFixture({ id: 555, kodQr: 'SC-0555', status: 'dostepna' }),
        status: 'dostarczona',
        zdjecie: '/api/uploads/relok-555.jpg',
      },
      {
        hulajnoga: taskScooterFixture({ id: 761, kodQr: 'SC-0761', status: 'w_serwisie' }),
        status: 'w_vanie',
        zdjecie: null,
      },
      {
        hulajnoga: taskScooterFixture({
          id: 640,
          kodQr: 'SC-0640',
          szerokosc: 50.058,
          dlugosc: 19.93,
          status: 'do_naladowania',
        }),
        status: 'do_pobrania',
        zdjecie: null,
      },
    ],
    checklista: relocationChecklistFixture,
    ...over,
  }
}

/**
 * Handlers for "Service – relocation" with a small in-memory state: pickup and deliver change what the GET returns,
 * so a refetch after a mutation shows the new status. Deliver follows the API checks: photo and checklist (`400`),
 * vehicle in the van (`409`), point inside the zone (`422 POZA_STREFA` with the distance).
 */
export function relocationHandlers(initial: RelocationView = relocationViewFixture()) {
  const view = structuredClone(initial)
  const zone = view.strefaDocelowa
  /** The task's own `hulajnogi` mirror the vehicles (same statuses). */
  const sync = () => {
    view.zadanie.hulajnogi = view.pojazdy.map(({ hulajnoga, status }) => ({ hulajnoga, status }))
  }

  return [
    http.get('/api/service/relocations/:taskId', ({ params }) =>
      Number(params.taskId) === view.zadanie.id
        ? HttpResponse.json(view)
        : apiError(404, 'NIE_ZNALEZIONO', 'Nie znaleziono relokacji.'),
    ),

    http.post('/api/service/relocations/:taskId/vehicles/:scooterId/pickup', ({ params }) => {
      const vehicle = vehicleOf(view, Number(params.scooterId))
      if (!vehicle) return apiError(404, 'NIE_ZNALEZIONO', 'Nie znaleziono pojazdu w zadaniu.')
      if (vehicle.status !== 'do_pobrania') {
        return apiError(409, 'KONFLIKT', 'Ten pojazd nie czeka na odbiór.')
      }
      vehicle.status = 'w_vanie'
      vehicle.hulajnoga.status = 'w_serwisie'
      sync()
      return HttpResponse.json(view)
    }),

    http.post(
      '/api/service/relocations/:taskId/vehicles/:scooterId/deliver',
      async ({ params, request }) => {
        const vehicle = vehicleOf(view, Number(params.scooterId))
        if (!vehicle) return apiError(404, 'NIE_ZNALEZIONO', 'Nie znaleziono pojazdu w zadaniu.')

        const form = await request.formData()
        // Only presence is checked: jsdom's FormData stringifies the test file (see test/files.ts), so the part
        // can arrive as a string here. Photo type and size are covered by the client-side tests.
        if (!form.has('zdjecie')) {
          return apiError(400, 'WALIDACJA', 'Popraw zaznaczone pola.', {
            zdjecie: 'Dodaj zdjęcie kontrolne.',
          })
        }
        const checklist = JSON.parse(String(form.get('checklista') ?? '[]')) as unknown[]
        if (!relocationChecklistFixture.every((item) => checklist.includes(item.klucz))) {
          return apiError(400, 'WALIDACJA', 'Popraw zaznaczone pola.', {
            checklista: 'Potwierdź wszystkie punkty listy.',
          })
        }
        if (vehicle.status !== 'w_vanie') {
          return apiError(409, 'KONFLIKT', 'Pojazd nie jest w vanie.')
        }

        const point = { lat: Number(form.get('szerokosc')), lng: Number(form.get('dlugosc')) }
        if (zone && !isInsideBox(point, zone.wielokat)) {
          const metres = zone.srodek
            ? Math.round(distanceMeters(point, { lat: zone.srodek[0], lng: zone.srodek[1] }))
            : 0
          return apiError(
            422,
            'POZA_STREFA',
            `Hulajnoga jest poza strefą docelową „${zone.nazwa}” (${metres} m od jej środka).`,
          )
        }

        vehicle.status = 'dostarczona'
        vehicle.zdjecie = `/api/uploads/relok-${vehicle.hulajnoga.id}.jpg`
        vehicle.hulajnoga.status = 'dostepna'
        const allDelivered = view.pojazdy.every((item) => item.status === 'dostarczona')
        if (allDelivered) view.zadanie.status = 'wykonane'
        sync()
        return HttpResponse.json(view)
      },
    ),
  ]
}

/** Coarse containment check for the fixture zone (bounding box of the ring). */
function isInsideBox(point: { lat: number; lng: number }, ring: [number, number][]): boolean {
  const lats = ring.map(([lat]) => lat)
  const lngs = ring.map(([, lng]) => lng)
  return (
    point.lat >= Math.min(...lats) &&
    point.lat <= Math.max(...lats) &&
    point.lng >= Math.min(...lngs) &&
    point.lng <= Math.max(...lngs)
  )
}
