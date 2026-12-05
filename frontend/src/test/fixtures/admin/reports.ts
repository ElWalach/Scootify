import { http, HttpResponse } from 'msw'
import type {
  AdminReport,
  AdminReportDetail,
  ReportUpdate,
  ServiceStaff,
} from '../../../api/admin/reports'
import type { ReportStatus } from '../../../components/ui'
import { REPORT_STATUS } from '../../../components/ui/Badge'
import { pageOf } from '../catalog'

/** Backend-style local time (`yyyy-MM-ddTHH:mm:ss`) for `minutes` ago, so the card age is stable. */
export const minutesAgo = (minutes: number) => {
  const d = new Date(Date.now() - minutes * 60_000)
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`
}

export const serviceStaffFixture: ServiceStaff[] = [
  { id: 14, imieNazwisko: 'Tomasz Wójcik', otwarteZadania: 2, otwarteZgloszenia: 1 },
  { id: 15, imieNazwisko: 'Ewa Mazur', otwarteZadania: 0, otwarteZgloszenia: 2 },
]

const reporter = { id: 9, imieNazwisko: 'Anna Nowak' }

export const adminReportsFixture: AdminReport[] = [
  {
    id: 1,
    hulajnoga: { id: 311, kodQr: 'SC-0311' },
    kategoria: 'hamulec',
    opis: 'Hamulec nie reaguje',
    niezdatna: true,
    priorytet: 'pilne',
    status: 'nowe',
    zglaszajacy: reporter,
    przypisany: null,
    zdjecie: null,
    utworzono: minutesAgo(12),
  },
  {
    id: 2,
    hulajnoga: { id: 872, kodQr: 'SC-0872' },
    kategoria: 'bateria',
    opis: null,
    niezdatna: false,
    priorytet: 'sredni',
    status: 'nowe',
    zglaszajacy: reporter,
    przypisany: null,
    zdjecie: null,
    utworzono: minutesAgo(25),
  },
  {
    id: 3,
    hulajnoga: { id: 125, kodQr: 'SC-0125' },
    kategoria: 'inne',
    opis: 'Pojazd poza strefą',
    niezdatna: false,
    priorytet: 'sredni',
    status: 'przypisane',
    zglaszajacy: reporter,
    przypisany: { id: 14, imieNazwisko: 'Tomasz Wójcik' },
    zdjecie: '/api/uploads/a1b2c3d4.jpg',
    utworzono: minutesAgo(60),
  },
  {
    id: 5,
    hulajnoga: { id: 918, kodQr: 'SC-0918' },
    kategoria: 'hamulec',
    opis: 'Luźna kierownica',
    niezdatna: false,
    priorytet: 'wysoki',
    status: 'w_naprawie',
    zglaszajacy: reporter,
    przypisany: { id: 14, imieNazwisko: 'Tomasz Wójcik' },
    zdjecie: null,
    utworzono: minutesAgo(60 * 30),
  },
  {
    id: 6,
    hulajnoga: { id: 555, kodQr: 'SC-0555' },
    kategoria: 'kod_qr',
    opis: null,
    niezdatna: false,
    priorytet: 'niski',
    status: 'rozwiazane',
    zglaszajacy: reporter,
    przypisany: { id: 15, imieNazwisko: 'Ewa Mazur' },
    zdjecie: null,
    utworzono: minutesAgo(60 * 24 * 5),
  },
]

/** Allowed status changes (`docs/api.md`, "Status machine"). */
const ALLOWED: Record<ReportStatus, ReportStatus[]> = {
  nowe: ['przypisane'],
  przypisane: ['w_naprawie'],
  w_naprawie: ['rozwiazane'],
  rozwiazane: ['przypisane'],
}

type Outcome = { status: number; json: object }

const fail = (
  status: number,
  kod: string,
  komunikat: string,
  pola: Record<string, string> = {},
) => ({
  status,
  json: { blad: { kod, komunikat, pola } },
})

/**
 * Stateful staff-side handlers for the fault board. Each call creates a fresh store seeded from
 * `adminReportsFixture`, so tests do not leak state. Mirrors the rules of `PATCH /api/admin/reports/{id}`.
 * Use: `beforeEach(() => server.use(...adminReportHandlers()))`.
 */
export function adminReportHandlers() {
  const reports: AdminReport[] = structuredClone(adminReportsFixture)

  const applyPatch = (id: number, body: ReportUpdate): Outcome => {
    const r = reports.find((x) => x.id === id)
    if (!r) return fail(404, 'NIE_ZNALEZIONO', 'Nie znaleziono zgłoszenia.')
    const staff = serviceStaffFixture.find((s) => s.id === body.przypisanyId)
    if (body.przypisanyId !== undefined && !staff) {
      return fail(400, 'WALIDACJA', 'Wybierz serwisanta.', { przypisanyId: 'Wybierz serwisanta.' })
    }
    if (body.notatka && body.status === undefined) {
      return fail(400, 'WALIDACJA', 'Notatka wymaga zmiany statusu.', {
        notatka: 'Notatka wymaga zmiany statusu.',
      })
    }
    const target =
      body.status ??
      (r.status === 'nowe' && body.przypisanyId !== undefined ? 'przypisane' : r.status)
    if (body.status === r.status) return fail(409, 'KONFLIKT', 'Zgłoszenie ma już ten status.')
    if (target !== r.status && !ALLOWED[r.status].includes(target)) {
      return fail(
        409,
        'KONFLIKT',
        `Nie można zmienić statusu z „${REPORT_STATUS[r.status].label}” na „${REPORT_STATUS[target].label}”.`,
      )
    }
    const assignee = body.przypisanyId ?? r.przypisany?.id
    if ((target === 'przypisane' || target === 'w_naprawie') && assignee === undefined) {
      return fail(409, 'KONFLIKT', 'Zgłoszenie wymaga serwisanta.')
    }
    if (target === 'rozwiazane' && body.przypisanyId !== undefined) {
      return fail(409, 'KONFLIKT', 'Nie można przypisać rozwiązanego zgłoszenia.')
    }

    Object.assign(r, {
      status: target,
      priorytet: body.priorytet ?? r.priorytet,
      przypisany: staff ? { id: staff.id, imieNazwisko: staff.imieNazwisko } : r.przypisany,
    })
    const detail: AdminReportDetail = { ...r, historia: [] }
    return { status: 200, json: detail }
  }

  return [
    http.get('/api/reports', ({ request }) => {
      const url = new URL(request.url)
      const status = url.searchParams.get('status')
      const liczba = Number(url.searchParams.get('liczba') ?? 20)
      const list = reports
        .filter((r) => !status || r.status === status)
        .sort((a, b) => b.utworzono.localeCompare(a.utworzono))
      return HttpResponse.json({ ...pageOf(list.slice(0, liczba)), liczba, razem: list.length })
    }),
    http.get('/api/reports/:id', ({ params }) => {
      const r = reports.find((x) => x.id === Number(params.id))
      if (!r)
        return HttpResponse.json(fail(404, 'NIE_ZNALEZIONO', 'Nie znaleziono zgłoszenia.').json, {
          status: 404,
        })
      const historia =
        r.status === 'nowe'
          ? []
          : [
              {
                id: 1,
                zStatusu: 'nowe' as const,
                naStatus: r.status,
                zmienil: { id: 1, login: 'admin@scootify.pl' },
                notatka: 'Przekazano do serwisu',
                zmieniono: r.utworzono,
              },
            ]
      return HttpResponse.json({ ...r, historia } satisfies AdminReportDetail)
    }),
    http.patch('/api/admin/reports/:id', async ({ params, request }) => {
      const result = applyPatch(Number(params.id), (await request.json()) as ReportUpdate)
      return HttpResponse.json(result.json, { status: result.status })
    }),
    http.get('/api/admin/service-staff', () => HttpResponse.json(pageOf(serviceStaffFixture))),
    http.post('/api/admin/tasks', async ({ request }) => {
      const body = (await request.json()) as {
        typ: string
        priorytet: string
        hulajnogaId?: number
      }
      return HttpResponse.json(
        {
          id: 1,
          typ: body.typ,
          status: 'otwarte',
          priorytet: body.priorytet,
          notatka: null,
          utworzono: minutesAgo(0),
          wykonano: null,
          zgloszenieId: null,
          hulajnoga: body.hulajnogaId
            ? { id: body.hulajnogaId, kodQr: `SC-${body.hulajnogaId}` }
            : null,
          strefaDocelowa: null,
          przypisany: null,
          hulajnogi: [],
        },
        { status: 201 },
      )
    }),
  ]
}
