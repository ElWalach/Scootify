import { http, HttpResponse } from 'msw'
import type {
  DiagnosticEntry,
  RepairStatus,
  StaffReport,
  StaffReportDetail,
} from '../../../api/service/repairs'
import type { ReportStatus } from '../../../components/ui'
import type { ScooterDetail } from '../../../api/types'
import { pageOf } from '../catalog'

/** Staff view of a report (docs/api.md "GET /api/reports" item). Default: the "Uszkodzony hamulec" repair. */
export const staffReportFixture = (over: Partial<StaffReport> = {}): StaffReport => ({
  id: 1182,
  hulajnoga: { id: 311, kodQr: 'SC-0311' },
  kategoria: 'hamulec',
  opis: 'Tylny hamulec nie reaguje, hulajnoga hamuje tylko silnikiem.',
  niezdatna: true,
  priorytet: 'pilne',
  status: 'przypisane',
  zglaszajacy: { id: 9, imieNazwisko: 'Anna Nowak' },
  przypisany: { id: 8, imieNazwisko: 'Adam Serwis' },
  zdjecie: null,
  utworzono: '2026-12-05T08:20:00',
  ...over,
})

/** `GET /api/reports/{id}` – the report plus its history (oldest first). */
export const staffReportDetailFixture = (
  over: Partial<StaffReportDetail> = {},
): StaffReportDetail => ({
  ...staffReportFixture(),
  historia: [
    {
      id: 1,
      zStatusu: null,
      naStatus: 'nowe',
      zmienil: { id: 9, login: 'klient@scootify.pl' },
      notatka: null,
      zmieniono: '2026-12-05T08:20:00',
    },
  ],
  ...over,
})

/** Unassigned new report, as in the "Nowe" group. */
export const newStaffReportFixture = (): StaffReport =>
  staffReportFixture({
    id: 1190,
    hulajnoga: { id: 125, kodQr: 'SC-0125' },
    kategoria: 'opona',
    opis: 'Przebita dętka',
    niezdatna: false,
    priorytet: 'wysoki',
    status: 'nowe',
    przypisany: null,
    zglaszajacy: { id: 10, imieNazwisko: 'Piotr Zieliński' },
    utworzono: '2026-12-05T09:00:00',
  })

/** Public scooter detail with `online` (`GET /api/scooters/{id}`). */
export const scooterOnlineFixture = (over: Partial<ScooterDetail> = {}): ScooterDetail => ({
  id: 311,
  kodQr: 'SC-0311',
  status: 'w_serwisie',
  bateria: 45,
  szerokosc: 50.0701,
  dlugosc: 19.9302,
  zasiegKm: 30,
  model: { id: 2, producent: 'Scootify', nazwa: 'S2', maxPredkosc: 25 },
  strefa: { id: 1, nazwa: 'Centrum', typ: 'parkowanie' },
  numerSeryjny: 'SN-0311',
  dataZakupu: '2025-03-01',
  online: true,
  ...over,
})

/** Diagnostic history, newest first. */
export const diagnosticsFixture: DiagnosticEntry[] = [
  {
    id: 31,
    test: 'hamulec',
    wynik: 'blad',
    serwisant: { id: 8, imieNazwisko: 'Adam Serwis' },
    wykonano: '2026-12-05T09:41:00',
  },
  {
    id: 30,
    test: 'swiatla',
    wynik: 'ok',
    serwisant: { id: 8, imieNazwisko: 'Adam Serwis' },
    wykonano: '2026-12-05T09:40:00',
  },
]

/** Status a repair step leads to, as stored in the report (`PATCH` status → report status). */
const STORED_STATUS: Record<RepairStatus, ReportStatus> = {
  przyjete: 'przypisane',
  w_naprawie: 'w_naprawie',
  naprawione: 'rozwiazane',
}

/**
 * Happy-path handlers for "Diagnostyka i naprawa". Filters `GET /api/reports` like the backend does
 * (`status`, `przypisany`), returns the default report for `GET /api/reports/:id`, and echoes the PATCH.
 * Override per test with `server.use(...)`.
 */
export const repairHandlers = [
  http.get('/api/reports', ({ request }) => {
    const url = new URL(request.url)
    const status = url.searchParams.get('status')
    const przypisany = url.searchParams.get('przypisany')
    const all = [staffReportFixture(), newStaffReportFixture()]
    const rows = all.filter(
      (r) =>
        (!status || r.status === status) &&
        (!przypisany || r.przypisany?.id === Number(przypisany)),
    )
    return HttpResponse.json(pageOf(rows))
  }),
  http.get('/api/reports/:id', ({ params }) =>
    Number(params.id) === 1182
      ? HttpResponse.json(staffReportDetailFixture())
      : HttpResponse.json(
          { blad: { kod: 'NIE_ZNALEZIONO', komunikat: 'Nie znaleziono zgłoszenia.', pola: {} } },
          { status: 404 },
        ),
  ),
  http.get('/api/scooters/:id', ({ params }) =>
    Number(params.id) === 311
      ? HttpResponse.json(scooterOnlineFixture())
      : HttpResponse.json(
          { blad: { kod: 'NIE_ZNALEZIONO', komunikat: 'Nie znaleziono hulajnogi.', pola: {} } },
          { status: 404 },
        ),
  ),
  http.get('/api/service/scooters/:id/tests', () => HttpResponse.json(pageOf(diagnosticsFixture))),
  http.post('/api/service/scooters/:id/tests', async ({ request }) => {
    const { test } = (await request.json()) as { test: DiagnosticEntry['test'] }
    const blad = test === 'hamulec'
    return HttpResponse.json({
      test,
      wynik: blad ? 'blad' : 'ok',
      komunikat: blad
        ? 'Test hamulca nie został zaliczony – otwarte zgłoszenie usterki hamulca.'
        : 'Test zaliczony.',
      wykonano: '2026-12-05T09:45:00',
    })
  }),
  http.patch('/api/service/reports/:id', async ({ request }) => {
    const body = (await request.json()) as { status: RepairStatus; notatka?: string }
    return HttpResponse.json(staffReportDetailFixture({ status: STORED_STATUS[body.status] }))
  }),
]
