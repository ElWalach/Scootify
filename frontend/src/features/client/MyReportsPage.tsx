import { Wrench } from 'lucide-react'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { apiUrl } from '../../api/client'
import { useMyReports } from '../../api/reports'
import type { Report } from '../../api/reports'
import {
  Button,
  Card,
  EmptyState,
  ErrorState,
  Pagination,
  PriorityBadge,
  ReportStatusBadge,
  Spinner,
} from '../../components/ui'
import { formatDateTime } from '../../lib/format'
import { ReportsHeader } from './reports/ReportsHeader'
import { categoryLabel } from './reports/categories'

const PAGE_SIZE = 20

export default function MyReportsPage() {
  const [page, setPage] = useState(1)
  const { data, isPending, isError, refetch } = useMyReports(page, PAGE_SIZE)

  return (
    <div className="flex flex-col gap-4 px-5 pt-3 pb-8 lg:mx-auto lg:w-full lg:max-w-5xl lg:px-8 lg:pt-6">
      <ReportsHeader title="Moje zgłoszenia" />
      {isPending && (
        <div className="flex justify-center py-12">
          <Spinner size={32} />
        </div>
      )}
      {isError && <ErrorState message="Nie udało się pobrać zgłoszeń." onRetry={() => refetch()} />}
      {data && data.elementy.length === 0 && (
        <EmptyState
          icon={<Wrench size={24} />}
          title="Nie masz jeszcze zgłoszeń"
          description="Jeśli coś jest nie tak z hulajnogą, daj nam znać."
          action={
            <Button as={Link} to="/app/zglos-usterke">
              Zgłoś usterkę
            </Button>
          }
        />
      )}
      {data && data.elementy.length > 0 && (
        <>
          <ul className="flex flex-col gap-3">
            {data.elementy.map((report) => (
              <li key={report.id}>
                <ReportCard report={report} />
              </li>
            ))}
          </ul>
          <div className="flex justify-center">
            <Pagination
              page={data.strona}
              pageCount={Math.ceil(data.razem / data.liczba)}
              onPageChange={setPage}
            />
          </div>
          <Button as={Link} to="/app/zglos-usterke" variant="outline" fullWidth>
            Zgłoś kolejną usterkę
          </Button>
        </>
      )}
    </div>
  )
}

function ReportCard({ report }: { report: Report }) {
  return (
    <Card className="flex flex-col gap-2 p-4">
      <div className="flex items-start justify-between gap-2">
        <div>
          <h2 className="text-ui text-ink">{report.hulajnoga.kodQr}</h2>
          <p className="text-body-ui text-ink">{categoryLabel(report.kategoria)}</p>
        </div>
        <ReportStatusBadge status={report.status} />
      </div>
      {report.opis && <p className="text-body-ui text-muted line-clamp-2">{report.opis}</p>}
      <div className="flex items-center justify-between gap-2">
        <time dateTime={report.utworzono} className="text-label text-muted">
          {formatDateTime(report.utworzono)}
        </time>
        <PriorityBadge priority={report.priorytet} />
      </div>
      {report.niezdatna && (
        <p className="text-label text-danger-fg">Oznaczono jako niezdatną do jazdy</p>
      )}
      {report.zdjecie && (
        <a
          href={apiUrl(`/uploads/${report.zdjecie}`)}
          target="_blank"
          rel="noreferrer"
          className="text-label text-brand self-start underline"
        >
          Zobacz zdjęcie
        </a>
      )}
    </Card>
  )
}
