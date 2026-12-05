import { useState } from 'react'
import { useAdminDashboard } from '../../api/admin/dashboard'
import type { AdminDashboard } from '../../api/admin/dashboard'
import { ErrorState, Spinner } from '../../components/ui'
import { CurrentReports } from './dashboard/CurrentReports'
import { DashboardHeader } from './dashboard/DashboardHeader'
import { FleetMap } from './dashboard/FleetMap'
import { KpiTiles } from './dashboard/KpiTiles'
import { StatusDistribution } from './dashboard/StatusDistribution'

/** `/admin` – KPI tiles, live fleet map, current fault reports and the status distribution (spec A-1). */
export default function DashboardPage() {
  const dashboard = useAdminDashboard()
  const [now] = useState(() => new Date())

  return (
    <div className="flex flex-col gap-6">
      <DashboardHeader now={now} />

      {dashboard.isPending && (
        <div className="flex justify-center py-16">
          <Spinner size={32} />
        </div>
      )}
      {dashboard.isError && !dashboard.data && (
        <ErrorState
          message="Nie udało się pobrać danych pulpitu. Spróbuj ponownie."
          onRetry={() => dashboard.refetch()}
        />
      )}
      {dashboard.data && <DashboardBody data={dashboard.data} now={now} />}
    </div>
  )
}

function DashboardBody({ data, now }: { data: AdminDashboard; now: Date }) {
  const fleetTotal = data.rozkladStatusow.reduce((sum, { liczba }) => sum + liczba, 0)
  return (
    <>
      <KpiTiles kpi={data.kpi} fleetTotal={fleetTotal} />
      <div className="grid grid-cols-1 gap-6 xl:grid-cols-[minmax(0,1fr)_360px]">
        <FleetMap />
        <div className="flex flex-col gap-6">
          <CurrentReports reports={data.biezaceZgloszenia} now={now} />
          <StatusDistribution distribution={data.rozkladStatusow} />
        </div>
      </div>
    </>
  )
}
