import { Bike } from 'lucide-react'
import { Link, useSearchParams } from 'react-router-dom'
import { useRideHistory } from '../../api/rideHistory'
import { Button, Chip, EmptyState, ErrorState, Spinner } from '../../components/ui'
import { DEFAULT_PERIOD, PERIOD_OPTIONS, groupRidesByDay, parsePeriod } from './rideHistory/utils'
import { RideCard } from './rideHistory/RideCard'
import { SummaryTiles } from './rideHistory/SummaryTiles'

/** `/app/przejazdy` – summary, period chips and the finished rides grouped by day (spec K-2). */
export default function RideHistoryPage() {
  const [params, setParams] = useSearchParams()
  const okres = parsePeriod(params.get('okres'))
  const history = useRideHistory(okres)

  const rides = history.data?.pages.flatMap((p) => p.elementy) ?? []
  const summary = history.data?.pages[0]?.podsumowanie

  return (
    <div className="flex flex-col gap-6 px-5 pt-6 pb-8 lg:mx-auto lg:w-full lg:max-w-5xl lg:px-8 lg:pt-8">
      <h1 className="text-h2 text-brand">Historia przejazdów</h1>

      {history.data && summary && <SummaryTiles summary={summary} />}

      <div role="group" aria-label="Okres" className="flex flex-wrap gap-2">
        {PERIOD_OPTIONS.map((option) => (
          <Chip
            key={option.value}
            pressed={option.value === okres}
            onClick={() =>
              setParams(option.value === DEFAULT_PERIOD ? {} : { okres: option.value })
            }
          >
            {option.label}
          </Chip>
        ))}
      </div>

      {history.isPending && (
        <div className="flex justify-center py-12">
          <Spinner size={32} />
        </div>
      )}
      {/* A failed next page keeps the loaded rides; only a failed first load replaces the content. */}
      {history.isError && !history.data && (
        <ErrorState
          message="Nie udało się pobrać historii przejazdów."
          onRetry={() => history.refetch()}
        />
      )}

      {history.data && summary && (
        <div aria-busy={history.isFetching || undefined} className="flex flex-col gap-6">
          {rides.length === 0 ? (
            <EmptyState
              icon={<Bike size={24} />}
              title="Nie masz jeszcze przejazdów"
              description="Wypożycz hulajnogę na mapie. Po przejeździe zobaczysz go tutaj."
              action={
                <Button as={Link} to="/app">
                  Przejdź do mapy
                </Button>
              }
            />
          ) : (
            <div className="flex flex-col gap-6">
              {groupRidesByDay(rides).map((group) => (
                <section
                  key={group.key}
                  aria-labelledby={`ride-day-${group.key}`}
                  className="flex flex-col gap-3"
                >
                  <h2 id={`ride-day-${group.key}`} className="text-ui text-ink">
                    {group.label}
                  </h2>
                  <ul className="flex flex-col gap-3">
                    {group.rides.map((ride) => (
                      <RideCard key={ride.id} ride={ride} />
                    ))}
                  </ul>
                </section>
              ))}
              {history.hasNextPage && (
                <Button
                  variant="outline"
                  fullWidth
                  onClick={() => history.fetchNextPage()}
                  loading={history.isFetchingNextPage}
                >
                  Pokaż więcej
                </Button>
              )}
              {history.isFetchNextPageError && (
                <p role="alert" className="text-body-ui text-danger-fg text-center">
                  Nie udało się pobrać kolejnych przejazdów.
                </p>
              )}
            </div>
          )}
        </div>
      )}
    </div>
  )
}
