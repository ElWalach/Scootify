import type { RepairStatus, ScooterTest, StaffReport } from '../../../api/service/repairs'
import type { ReportStatus } from '../../../components/ui'

/** Repair stepper, in order: Przyjęte → W naprawie → Naprawione (design service-04). */
export const REPAIR_STEPS: { status: RepairStatus; label: string }[] = [
  { status: 'przyjete', label: 'Przyjęte' },
  { status: 'w_naprawie', label: 'W naprawie' },
  { status: 'naprawione', label: 'Naprawione' },
]

/**
 * How many repair steps are behind a report: `nowe` 0 (not accepted yet), `przypisane` 1 (accepted),
 * `w_naprawie` 2, `rozwiazane` 3 (all done).
 */
export function stepsDone(status: ReportStatus): number {
  switch (status) {
    case 'nowe':
      return 0
    case 'przypisane':
      return 1
    case 'w_naprawie':
      return 2
    case 'rozwiazane':
      return 3
  }
}

/**
 * Stepper index selected by default: the next step to do (the last one for a finished repair).
 */
export function defaultStep(status: ReportStatus): number {
  return Math.min(stepsDone(status), REPAIR_STEPS.length - 1)
}

/**
 * The PATCH calls that move a report from its current step to `target`, in order, e.g. `nowe` → `naprawione`
 * is `przyjete`, `w_naprawie`, `naprawione` (the backend accepts one transition at a time).
 * Empty when there is nothing to do.
 */
export function repairPlan(status: ReportStatus, target: number): RepairStatus[] {
  return REPAIR_STEPS.slice(stepsDone(status), target + 1).map((step) => step.status)
}

/** The four remote tests of the grid (docs/api.md `POST …/tests`), with their Polish labels. */
export const REMOTE_TESTS: { test: ScooterTest; label: string }[] = [
  { test: 'sygnal', label: 'Sygnał dźwiękowy' },
  { test: 'swiatla', label: 'Światła' },
  { test: 'blokada', label: 'Blokada koła' },
  { test: 'hamulec', label: 'Czujnik hamulca' },
]

export const testLabel = (test: ScooterTest): string =>
  REMOTE_TESTS.find((item) => item.test === test)?.label ?? test

/** Repair list groups, in on-screen order. */
export const REPAIR_GROUPS: { status: ReportStatus; label: string }[] = [
  { status: 'nowe', label: 'Nowe' },
  { status: 'przypisane', label: 'Przypisane do mnie' },
  { status: 'w_naprawie', label: 'W naprawie' },
  { status: 'rozwiazane', label: 'Naprawione' },
]

/** Reports of one group, keeping the order of the API (newest first). */
export function groupReports(reports: StaffReport[], status: ReportStatus): StaffReport[] {
  return reports.filter((report) => report.status === status)
}

/** Report number as shown in the header and the list, e.g. `Z-1182`. */
export const reportNumber = (id: number): string => `Z-${id}`
