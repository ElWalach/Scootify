import { Bike } from 'lucide-react'
import type { ComponentPropsWithRef } from 'react'
import { Field } from '../../../components/ui'

type Props = {
  /** Resolved default scooter (from `?hulajnoga=` or the last ride); `undefined` while unknown. */
  scooter?: { kodQr: string }
  hint: string
  loading: boolean
  manual: boolean
  onToggleManual: () => void
  codeError?: string
  codeInput: ComponentPropsWithRef<'input'>
}

/** "SC-0427 · Ostatni przejazd · Zmień" card, or a code input when there is no default / the user wants another. */
export function ScooterPicker({
  scooter,
  hint,
  loading,
  manual,
  onToggleManual,
  codeError,
  codeInput,
}: Props) {
  return (
    <section aria-label="Hulajnoga" className="bg-surface rounded-card flex flex-col gap-3 p-3.5">
      {!manual && (
        <div className="flex items-center gap-3">
          <span
            aria-hidden
            className="text-brand flex size-10 shrink-0 items-center justify-center rounded-full bg-white"
          >
            <Bike size={20} />
          </span>
          <div className="min-w-0 flex-1">
            {loading ? (
              <p className="text-body-ui text-muted">Szukamy Twojej hulajnogi…</p>
            ) : (
              <>
                <p className="text-ui text-ink">{scooter?.kodQr}</p>
                <p className="text-label text-muted">{hint}</p>
              </>
            )}
          </div>
          {!loading && (
            <button type="button" onClick={onToggleManual} className="text-ui text-brand px-2 py-1">
              Zmień
            </button>
          )}
        </div>
      )}
      {manual && (
        <>
          <Field
            label="Kod hulajnogi"
            placeholder="np. SC-0427"
            autoComplete="off"
            autoCapitalize="characters"
            hint="Kod znajdziesz na kierownicy, obok kodu QR."
            error={codeError}
            {...codeInput}
          />
          {scooter && (
            <button
              type="button"
              onClick={onToggleManual}
              className="text-ui text-brand self-start"
            >
              Użyj {scooter.kodQr}
            </button>
          )}
        </>
      )}
    </section>
  )
}
