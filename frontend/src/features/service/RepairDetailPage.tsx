import { Bike, ChevronLeft, Camera } from 'lucide-react'
import { Link, useParams } from 'react-router-dom'
import { useStaffReport } from '../../api/service/repairs'
import type { StaffReportDetail } from '../../api/service/repairs'
import { useScooter } from '../../api/catalog'
import { resolveApiUrl } from '../../api/client'
import {
  Badge,
  EmptyState,
  ErrorState,
  PriorityBadge,
  Spinner,
  StatusBadge,
} from '../../components/ui'
import { categoryLabel } from '../client/reports/categories'
import { RemoteTests } from './repairs/RemoteTests'
import { RepairSteps } from './repairs/RepairSteps'
import { reportNumber } from './repairs/display'

/** Serwis · Diagnostyka i naprawa: one report with its scooter, remote tests and the repair stepper. */
export default function RepairDetailPage() {
  const { id } = useParams()
  const reportId = Number(id)
  const report = useStaffReport(reportId)
  const data = report.data

  return (
    <div className="bg-surface flex min-h-[calc(100dvh-4rem)] flex-col gap-5 px-5 pt-4 pb-8 lg:mx-auto lg:min-h-dvh lg:max-w-6xl lg:px-8 lg:pt-8">
      <header className="flex items-center gap-3">
        <Link
          to="/serwis/naprawy"
          aria-label="Wróć do listy napraw"
          className="rounded-btn text-ink -ml-2 flex size-10 items-center justify-center hover:bg-white"
        >
          <ChevronLeft aria-hidden size={24} />
        </Link>
        <h1 className="text-h2 text-brand">Diagnostyka</h1>
      </header>

      {report.isPending && reportId > 0 && (
        <div className="flex justify-center py-12">
          <Spinner size={32} />
        </div>
      )}
      {report.isError && !data && (
        <ErrorState
          title="Nie udało się pobrać zgłoszenia"
          message="Nie udało się pobrać danych zgłoszenia. Spróbuj ponownie."
          onRetry={() => report.refetch()}
        />
      )}
      {(!(reportId > 0) || (report.isSuccess && !data)) && (
        <EmptyState title="Nie znaleziono zgłoszenia" description="Takiego zgłoszenia nie ma." />
      )}

      {data && <ReportView report={data} />}
    </div>
  )
}

function ReportView({ report }: { report: StaffReportDetail }) {
  const scooter = useScooter(report.hulajnoga.id)
  const vehicle = scooter.data

  // Phone: one column. Desktop (lg): vehicle and report on the left, remote tests and the repair stepper on the right.
  return (
    <div className="flex flex-col gap-5 lg:grid lg:grid-cols-2 lg:items-start lg:gap-6">
      <div className="flex flex-col gap-5">
        {vehicle ? (
          <div className="rounded-card border-line flex items-center gap-4 border bg-white p-4">
            <span
              aria-hidden
              className="bg-danger-bg text-brand rounded-btn flex size-14 shrink-0 items-center justify-center"
            >
              <Bike size={30} />
            </span>
            <div className="flex min-w-0 flex-col gap-2">
              <h2 className="text-h3 text-ink truncate">
                {`${vehicle.kodQr} · ${vehicle.model.producent} ${vehicle.model.nazwa}`}
              </h2>
              <div className="flex flex-wrap items-center gap-2">
                <StatusBadge status={vehicle.status} />
                <Badge tone={vehicle.online ? 'success' : 'neutral'}>
                  {vehicle.online ? 'Online' : 'Offline'}
                </Badge>
                <Badge tone="warning">{`${vehicle.bateria}%`}</Badge>
              </div>
            </div>
          </div>
        ) : (
          scooter.isError && (
            <p role="alert" className="text-body-ui text-danger-fg">
              Nie udało się pobrać danych hulajnogi.
            </p>
          )
        )}

        <div className="rounded-card border-line flex flex-col gap-3 border bg-white p-5">
          <div className="flex items-center justify-between gap-3">
            <span className="text-body-ui text-muted font-semibold">
              {`Zgłoszenie #${reportNumber(report.id)}`}
            </span>
            <PriorityBadge priority={report.priorytet} />
          </div>
          <h2 className="text-h3 text-ink">{categoryLabel(report.kategoria)}</h2>
          {report.opis && <p className="text-body-ui text-muted">{`„${report.opis}” — klient`}</p>}
          <ReportPhoto url={report.zdjecie} />
        </div>
      </div>

      <div className="flex flex-col gap-5">
        <section aria-labelledby="testy-zdalne" className="flex flex-col gap-3">
          <h2 id="testy-zdalne" className="text-ui text-ink">
            Testy zdalne
          </h2>
          <RemoteTests scooterId={report.hulajnoga.id} />
        </section>

        <section aria-labelledby="status-naprawy" className="flex flex-col gap-3">
          <h2 id="status-naprawy" className="text-ui text-ink">
            Status naprawy
          </h2>
          <RepairSteps report={report} />
        </section>
      </div>
    </div>
  )
}

/** Photo of the report: the uploaded image, or three empty slots like the design when there is none. */
function ReportPhoto({ url }: { url: string | null }) {
  if (url) {
    return (
      <img
        src={resolveApiUrl(url) ?? undefined}
        alt="Zdjęcie zgłoszenia"
        className="rounded-btn bg-line h-48 w-full object-cover"
      />
    )
  }
  return (
    <div className="flex gap-3">
      {[0, 1, 2].map((slot) => (
        <span
          key={slot}
          aria-hidden
          className="bg-line text-muted rounded-btn flex h-12 w-16 items-center justify-center"
        >
          <Camera size={18} />
        </span>
      ))}
    </div>
  )
}
