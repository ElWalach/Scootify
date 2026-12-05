import { useForm } from 'react-hook-form'
import { useState } from 'react'
import { resolveApiUrl } from '../../../api/client'
import type { AdminReportDetail, ReportUpdate } from '../../../api/admin/reports'
import { useReport, useServiceStaff, useUpdateReport } from '../../../api/admin/reports'
import {
  Button,
  ErrorState,
  Modal,
  PriorityBadge,
  ReportStatusBadge,
  SelectField,
  Spinner,
  TextareaField,
} from '../../../components/ui'
import type { Priority } from '../../../components/ui'
import { PRIORITY, REPORT_STATUS } from '../../../components/ui/Badge'
import { formatDateTime } from '../../../lib/format'
import { categoryLabel } from '../../client/reports/categories'
import { QUICK_ACTIONS, errorMessage } from './board'

type ReportDetailsModalProps = { reportId: number | null; onClose: () => void }

/** Details dialog of one report: photo, history, assignee + priority form, and the status move with a note. */
export function ReportDetailsModal({ reportId, onClose }: ReportDetailsModalProps) {
  return (
    <Modal
      open={reportId !== null}
      onClose={onClose}
      title="Szczegóły zgłoszenia"
      className="max-w-xl"
    >
      {reportId !== null && <DetailsBody reportId={reportId} />}
    </Modal>
  )
}

function DetailsBody({ reportId }: { reportId: number }) {
  const detail = useReport(reportId)
  const update = useUpdateReport()

  if (detail.isPending) {
    return (
      <div className="flex justify-center py-12">
        <Spinner size={32} />
      </div>
    )
  }
  if (detail.isError) {
    return (
      <ErrorState message="Nie udało się pobrać zgłoszenia." onRetry={() => detail.refetch()} />
    )
  }
  const r = detail.data
  return (
    <div className="flex flex-col gap-5">
      <div className="flex flex-col gap-2">
        <h3 className="text-h3 text-ink">
          {r.hulajnoga.kodQr} · {categoryLabel(r.kategoria)}
        </h3>
        <div className="flex flex-wrap gap-2">
          <ReportStatusBadge status={r.status} />
          <PriorityBadge priority={r.priorytet} />
        </div>
      </div>

      <dl className="text-body-ui grid grid-cols-[auto_1fr] gap-x-4 gap-y-1">
        <dt className="text-muted">Zgłaszający</dt>
        <dd className="text-ink">{r.zglaszajacy.imieNazwisko}</dd>
        <dt className="text-muted">Utworzono</dt>
        <dd className="text-ink">
          <time dateTime={r.utworzono}>{formatDateTime(r.utworzono)}</time>
        </dd>
        <dt className="text-muted">Opis</dt>
        <dd className="text-ink">{r.opis ?? 'Brak opisu'}</dd>
        {r.niezdatna && (
          <>
            <dt className="text-muted">Stan</dt>
            <dd className="text-danger-fg">Niezdatna do jazdy</dd>
          </>
        )}
      </dl>

      {r.zdjecie && (
        <img
          src={resolveApiUrl(r.zdjecie) ?? undefined}
          alt={`Zdjęcie usterki ${r.hulajnoga.kodQr}`}
          className="rounded-card max-h-64 w-full object-cover"
        />
      )}

      {update.isError && (
        <p role="alert" className="text-body-ui text-danger-fg">
          {errorMessage(update.error)}
        </p>
      )}

      <AssignForm
        key={`${r.status}-${r.priorytet}-${r.przypisany?.id ?? ''}`}
        report={r}
        update={update}
      />
      <StatusMove report={r} update={update} />
      <History report={r} />
    </div>
  )
}

type AssignValues = { przypisanyId: string; priorytet: Priority }

/** Assignee and priority. Assigning a `nowe` report moves it to `przypisane` in the same PATCH. */
function AssignForm({
  report,
  update,
}: {
  report: AdminReportDetail
  update: ReturnType<typeof useUpdateReport>
}) {
  const staff = useServiceStaff()
  const closed = report.status === 'rozwiazane'
  const {
    register,
    handleSubmit,
    formState: { errors, isDirty },
  } = useForm<AssignValues>({
    defaultValues: {
      przypisanyId: report.przypisany ? String(report.przypisany.id) : '',
      priorytet: report.priorytet,
    },
  })

  const onSubmit = handleSubmit((values) => {
    const body: ReportUpdate = {}
    if (values.przypisanyId && Number(values.przypisanyId) !== report.przypisany?.id) {
      body.przypisanyId = Number(values.przypisanyId)
      if (report.status === 'nowe') body.status = 'przypisane'
    }
    if (values.priorytet !== report.priorytet) body.priorytet = values.priorytet
    if (Object.keys(body).length > 0) update.mutate({ id: report.id, body })
  })

  return (
    <form
      onSubmit={onSubmit}
      noValidate
      className="bg-surface rounded-card flex flex-col gap-4 p-4"
    >
      <h4 className="text-ui text-ink">Przypisanie i priorytet</h4>
      <SelectField
        label="Serwisant"
        disabled={closed}
        hint={closed ? 'Rozwiązanego zgłoszenia nie można przypisać.' : undefined}
        error={errors.przypisanyId?.message}
        {...register('przypisanyId', {
          validate: (value) => closed || value !== '' || 'Wybierz serwisanta.',
        })}
      >
        <option value="">Wybierz serwisanta</option>
        {(staff.data?.elementy ?? []).map((s) => (
          <option key={s.id} value={s.id}>
            {s.imieNazwisko}
          </option>
        ))}
      </SelectField>
      <SelectField label="Priorytet" {...register('priorytet')}>
        {(Object.keys(PRIORITY) as Priority[]).map((p) => (
          <option key={p} value={p}>
            {PRIORITY[p].label}
          </option>
        ))}
      </SelectField>
      <Button type="submit" fullWidth loading={update.isPending} disabled={!isDirty}>
        Zapisz zmiany
      </Button>
    </form>
  )
}

/** The status move (`przypisane → w_naprawie → rozwiazane → przypisane`) with an optional note for the history. */
function StatusMove({
  report,
  update,
}: {
  report: AdminReportDetail
  update: ReturnType<typeof useUpdateReport>
}) {
  const [note, setNote] = useState('')
  const quick = QUICK_ACTIONS[report.status]
  return (
    <section aria-labelledby="status-move-title" className="flex flex-col gap-3">
      <h4 id="status-move-title" className="text-ui text-ink">
        Zmiana statusu
      </h4>
      {quick ? (
        <>
          <TextareaField
            label="Notatka (opcjonalnie)"
            hint="Zapisywana w historii zgłoszenia."
            maxLength={500}
            value={note}
            onChange={(e) => setNote(e.target.value)}
          />
          <Button
            variant="outline"
            className="self-start"
            loading={update.isPending}
            onClick={() =>
              update.mutate({
                id: report.id,
                body: { status: quick.next, notatka: note.trim() || undefined },
              })
            }
          >
            {quick.label}
          </Button>
        </>
      ) : (
        <p className="text-body-ui text-muted">
          Najpierw przypisz serwisanta – zgłoszenie przejdzie do „Przypisane”.
        </p>
      )}
    </section>
  )
}

function History({ report }: { report: AdminReportDetail }) {
  return (
    <section aria-labelledby="history-title" className="flex flex-col gap-3">
      <h4 id="history-title" className="text-ui text-ink">
        Historia
      </h4>
      {report.historia.length === 0 ? (
        <p className="text-body-ui text-muted">Brak zmian statusu.</p>
      ) : (
        <ol className="flex flex-col gap-3">
          {report.historia.map((h) => (
            <li key={h.id} className="text-body-ui flex flex-col gap-0.5">
              <p className="text-ink font-semibold">
                {h.zStatusu
                  ? `${REPORT_STATUS[h.zStatusu].label} → ${REPORT_STATUS[h.naStatus].label}`
                  : `Utworzono: ${REPORT_STATUS[h.naStatus].label}`}
              </p>
              <p className="text-label text-muted">
                <time dateTime={h.zmieniono}>{formatDateTime(h.zmieniono)}</time>
                {h.zmienil && ` · ${h.zmienil.login}`}
              </p>
              {h.notatka && <p className="text-ink">{h.notatka}</p>}
            </li>
          ))}
        </ol>
      )}
    </section>
  )
}
