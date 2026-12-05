import clsx from 'clsx'
import { Check } from 'lucide-react'
import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { ApiError } from '../../../api/client'
import { useUpdateRepairStatus } from '../../../api/service/repairs'
import type { StaffReportDetail } from '../../../api/service/repairs'
import { Button, TextareaField } from '../../../components/ui'
import { defaultStep, REPAIR_STEPS, repairPlan, reportNumber, stepsDone } from './display'

/** Route of the repair list, where a finished repair returns to. */
const LIST_PATH = '/serwis/naprawy'

/**
 * "Status naprawy": the stepper Przyjęte → W naprawie → Naprawione and an optional note. Saving sends one
 * `PATCH /api/service/reports/{id}` per step between the stored status and the chosen one, in order. After
 * "Naprawione" the caller returns to the list with a success notice.
 */
export function RepairSteps({ report }: { report: StaffReportDetail }) {
  const navigate = useNavigate()
  const update = useUpdateRepairStatus(report.id)
  // `null` = follow the stored status (no choice made yet); reset after each save.
  const [chosen, setChosen] = useState<number | null>(null)
  const [note, setNote] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)

  const done = stepsDone(report.status)
  const selected = chosen ?? defaultStep(report.status)
  const finished = report.status === 'rozwiazane'

  if (finished) {
    return (
      <div
        role="status"
        className="rounded-card border-line flex flex-col gap-2 border bg-white p-5"
      >
        <p className="text-ui text-success-fg">Naprawa zakończona</p>
        <p className="text-body-ui text-muted">
          Zgłoszenie {reportNumber(report.id)} jest zamknięte.
        </p>
      </div>
    )
  }

  const save = async () => {
    setError(null)
    setNotice(null)
    const plan = repairPlan(report.status, selected)
    const text = note.trim()
    try {
      for (const [index, status] of plan.entries()) {
        const last = index === plan.length - 1
        await update.mutateAsync({ status, ...(last && text ? { notatka: text } : {}) })
      }
    } catch (failure) {
      setError(
        failure instanceof ApiError
          ? failure.komunikat
          : 'Nie udało się zapisać statusu naprawy. Spróbuj ponownie.',
      )
      return
    }
    setChosen(null)
    setNote('')
    if (selected === REPAIR_STEPS.length - 1) {
      navigate(LIST_PATH, {
        state: { notice: `Naprawa zgłoszenia ${reportNumber(report.id)} zakończona.` },
      })
      return
    }
    setNotice('Status naprawy zapisany.')
  }

  return (
    <form
      className="flex flex-col gap-4"
      onSubmit={(event) => {
        event.preventDefault()
        void save()
      }}
    >
      <fieldset className="flex flex-col gap-2">
        <legend className="sr-only">Status naprawy</legend>
        <div className="bg-surface rounded-btn grid grid-cols-3 gap-1 p-1">
          {REPAIR_STEPS.map((step, index) => {
            const isDone = index < done
            const isSelected = index === selected
            return (
              <label
                key={step.status}
                className={clsx(
                  'text-body-ui rounded-btn focus-within:outline-brand flex h-10 cursor-pointer items-center justify-center gap-1 px-2 text-center font-medium transition-colors',
                  isSelected ? 'text-brand bg-white shadow-sm' : 'text-muted',
                  isDone && 'text-success-fg',
                  isDone && 'cursor-default',
                )}
              >
                <input
                  type="radio"
                  name="status-naprawy"
                  value={step.status}
                  checked={isSelected}
                  disabled={isDone || update.isPending}
                  onChange={() => setChosen(index)}
                  className="sr-only"
                />
                {isDone && <Check aria-hidden size={14} />}
                {step.label}
              </label>
            )
          })}
        </div>
      </fieldset>

      <TextareaField
        label="Notatka (opcjonalnie)"
        hint="Zapisana w historii zgłoszenia, maks. 500 znaków."
        maxLength={500}
        rows={3}
        value={note}
        onChange={(event) => setNote(event.target.value)}
      />

      {error && (
        <p role="alert" className="text-body-ui text-danger-fg">
          {error}
        </p>
      )}
      {notice && (
        <p role="status" className="text-body-ui text-success-fg">
          {notice}
        </p>
      )}

      <Button type="submit" fullWidth loading={update.isPending} disabled={selected < done}>
        Zapisz status naprawy
      </Button>
    </form>
  )
}
