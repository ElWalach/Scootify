import { Camera, RotateCcw } from 'lucide-react'
import { useEffect, useId, useMemo, useState } from 'react'
import type { ChangeEvent } from 'react'
import { photoError } from '../../client/reports/PhotoPicker'

type Props = { file: File | null; onChange: (file: File | null) => void; error?: string }

/**
 * Control photo of a delivery: the camera opens straight away on phones (`capture="environment"`). Accepts JPEG/PNG
 * up to 5 MB, the same rules as the server; a preview replaces the dashed box once a photo is chosen.
 */
export function ControlPhotoInput({ file, onChange, error }: Props) {
  const inputId = useId()
  const [problem, setProblem] = useState<string>()
  const preview = useMemo(() => (file ? URL.createObjectURL(file) : undefined), [file])

  useEffect(() => {
    if (!preview) return
    return () => URL.revokeObjectURL(preview)
  }, [preview])

  const pick = (e: ChangeEvent<HTMLInputElement>) => {
    const chosen = e.target.files?.[0]
    e.target.value = ''
    if (!chosen) return
    const next = photoError(chosen)
    setProblem(next ?? undefined)
    if (!next) onChange(chosen)
  }

  const message = problem ?? error
  return (
    <div className="flex flex-col gap-2">
      <span className="text-ui text-ink">Zdjęcie kontrolne</span>
      {file && preview ? (
        <div className="rounded-card border-line relative overflow-hidden border">
          <img
            src={preview}
            alt="Podgląd zdjęcia kontrolnego"
            className="h-40 w-full object-cover"
          />
          <label
            htmlFor={inputId}
            className="bg-ink text-body-ui absolute right-2 bottom-2 flex cursor-pointer items-center gap-1.5 rounded-full px-3 py-1.5 font-semibold text-white"
          >
            <RotateCcw aria-hidden size={14} />
            Zrób ponownie
          </label>
        </div>
      ) : (
        <label
          htmlFor={inputId}
          className="rounded-card border-brand bg-danger-bg flex cursor-pointer flex-col items-center gap-3 border border-dashed px-4 py-5 text-center focus-within:outline-2 focus-within:outline-offset-2 focus-within:outline-(--color-accent)"
        >
          <span
            aria-hidden
            className="bg-brand flex size-12 items-center justify-center rounded-full text-white"
          >
            <Camera size={22} />
          </span>
          <span className="text-h3 text-brand">Zrób zdjęcie kontrolne</span>
          <span className="text-label text-muted">Pojazd musi być widoczny w całości</span>
        </label>
      )}
      <input
        id={inputId}
        type="file"
        accept="image/jpeg,image/png"
        capture="environment"
        aria-label="Plik zdjęcia kontrolnego"
        aria-invalid={message ? true : undefined}
        aria-describedby={message ? `${inputId}-error` : undefined}
        className="sr-only"
        onChange={pick}
      />
      {message && (
        <p id={`${inputId}-error`} role="alert" className="text-label text-danger-fg">
          {message}
        </p>
      )}
    </div>
  )
}
