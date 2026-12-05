import { PencilLine } from 'lucide-react'
import { useState } from 'react'
import type { FormEvent } from 'react'
import { useSearchParams } from 'react-router-dom'
import { useScooterByCode } from '../../api/service/scooters'
import { useServiceTasks } from '../../api/service/tasks'
import { Button, Field } from '../../components/ui'
import { QrScanner } from '../../components/qr'
import { taskTitle } from './tasks/display'
import { ScooterSheet } from './scanner/ScooterSheet'
import { useIsDesktop } from './useIsDesktop'

/**
 * Serwis-03 · Skaner QR: the camera reads the code on the scooter's handlebar, or the serwisant types it. The found
 * scooter is shown in a sheet with "Wymień baterię" and "Pobierz do vana". `?zadanie=<id>` (from the task list)
 * names the task the visit is for.
 * Desktop (lg): the typed code is the primary path (always open, beside a smaller viewfinder).
 */
export default function ScannerPage() {
  const [params] = useSearchParams()
  const taskId = Number(params.get('zadanie')) || null
  const [code, setCode] = useState<string | null>(null)
  const [manualOpen, setManualOpen] = useState(false)
  const isDesktop = useIsDesktop()
  const lookup = useScooterByCode(code)
  const manualVisible = isDesktop || manualOpen

  /** Same code again (typed while its sheet is open) refetches instead of keeping the old answer. */
  const search = (value: string) => {
    setManualOpen(false)
    if (value === code) void lookup.refetch()
    else setCode(value)
  }

  return (
    <div className="bg-ink flex min-h-[calc(100dvh-4rem)] flex-col gap-6 px-5 pt-8 pb-8 text-white lg:min-h-dvh lg:px-8 lg:pt-8">
      <header className="flex flex-col gap-2 text-center lg:text-left">
        <h1 className="text-h2">Skanuj kod QR</h1>
        <p className="text-body-ui text-line">Nakieruj aparat na kod QR na kierownicy pojazdu</p>
      </header>

      {taskId !== null && <TaskContext taskId={taskId} />}

      <div className="flex flex-col gap-6 lg:grid lg:grid-cols-2 lg:items-start lg:gap-10">
        <QrScanner
          active={code === null}
          onDecode={search}
          className="lg:max-w-[200px] lg:self-center"
        />

        <div className="flex flex-col gap-6">
          <div className="flex flex-col items-center gap-4">
            {!isDesktop && (
              <button
                type="button"
                aria-expanded={manualOpen}
                onClick={() => setManualOpen((open) => !open)}
                className="text-ui flex h-11 items-center gap-2 rounded-full border border-white/40 px-5 font-semibold text-white hover:bg-white/10"
              >
                <PencilLine aria-hidden size={18} />
                Wpisz ID ręcznie
              </button>
            )}
            {manualVisible && <ManualCodeForm onSearch={search} />}
          </div>

          {code !== null && (
            <ScooterSheet code={code} lookup={lookup} onRescan={() => setCode(null)} />
          )}
        </div>
      </div>
    </div>
  )
}

/** The typed fallback for a missing or refused camera: the same lookup as a scan. */
function ManualCodeForm({ onSearch }: { onSearch: (code: string) => void }) {
  const [value, setValue] = useState('')
  const [error, setError] = useState<string | null>(null)

  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    const code = value.trim()
    if (!code) {
      setError('Wpisz kod hulajnogi, np. SC-0203.')
      return
    }
    setError(null)
    onSearch(code)
  }

  return (
    <form
      id="manual-code-form"
      onSubmit={submit}
      noValidate
      className="rounded-card text-ink flex w-full flex-col gap-3 bg-white p-4"
    >
      <Field
        label="ID hulajnogi (kod QR)"
        name="kodQr"
        placeholder="np. SC-0203"
        autoComplete="off"
        autoCapitalize="characters"
        spellCheck={false}
        value={value}
        onChange={(event) => setValue(event.target.value)}
        error={error ?? undefined}
      />
      <Button type="submit" fullWidth>
        Szukaj
      </Button>
    </form>
  )
}

/** Names the task from `?zadanie=` (looked up among the open tasks), so the serwisant knows which one the visit is for. */
function TaskContext({ taskId }: { taskId: number }) {
  const tasks = useServiceTasks({ liczba: 100 })
  const task = tasks.data?.elementy.find((item) => item.id === taskId)

  let text = `Zadanie #${taskId} nie jest już otwarte.`
  if (task) {
    text = `Zadanie: ${taskTitle(task)}${task.hulajnoga ? ` · ${task.hulajnoga.kodQr}` : ''}`
  } else if (tasks.isPending) {
    text = 'Ładowanie zadania…'
  } else if (tasks.isError) {
    text = 'Nie udało się pobrać zadania.'
  }

  return (
    <p role="status" className="rounded-btn text-body-ui bg-white/10 px-4 py-3 text-center">
      {text}
    </p>
  )
}
