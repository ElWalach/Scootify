import { Camera, X } from 'lucide-react'
import { useEffect, useId, useMemo, useState } from 'react'
import type { ChangeEvent } from 'react'

export const MAX_PHOTO_BYTES = 5 * 1024 * 1024
const PHOTO_ERROR = 'Dodaj zdjęcie w formacie JPG lub PNG o rozmiarze do 5 MB.'

/** `null` when the file is acceptable, otherwise the Polish error message. */
export function photoError(file: File): string | null {
  const okType = file.type === 'image/jpeg' || file.type === 'image/png'
  return okType && file.size <= MAX_PHOTO_BYTES ? null : PHOTO_ERROR
}

type Props = { file: File | null; onChange: (file: File | null) => void }

/** Dashed "Dodaj zdjęcie" drop box with a preview once a valid JPEG/PNG ≤ 5 MB is chosen. */
export function PhotoPicker({ file, onChange }: Props) {
  const inputId = useId()
  const [error, setError] = useState<string>()
  const preview = useMemo(() => (file ? URL.createObjectURL(file) : undefined), [file])

  useEffect(() => {
    if (!preview) return
    return () => URL.revokeObjectURL(preview)
  }, [preview])

  const pick = (e: ChangeEvent<HTMLInputElement>) => {
    const chosen = e.target.files?.[0]
    e.target.value = ''
    if (!chosen) return
    const problem = photoError(chosen)
    setError(problem ?? undefined)
    if (!problem) onChange(chosen)
  }

  return (
    <div className="flex flex-col gap-2">
      <span className="text-ui text-ink">Zdjęcie (opcjonalnie)</span>
      {file ? (
        <div className="rounded-card border-line relative overflow-hidden border">
          {preview && (
            <img src={preview} alt="Podgląd zdjęcia usterki" className="h-40 w-full object-cover" />
          )}
          <button
            type="button"
            onClick={() => onChange(null)}
            aria-label="Usuń zdjęcie"
            className="bg-ink absolute top-2 right-2 flex size-8 items-center justify-center rounded-full text-white"
          >
            <X aria-hidden size={16} />
          </button>
        </div>
      ) : (
        <label
          htmlFor={inputId}
          className="rounded-card border-muted bg-surface text-muted focus-within:border-brand flex h-[100px] cursor-pointer flex-col items-center justify-center gap-2 border border-dashed"
        >
          <Camera aria-hidden size={28} />
          <span className="text-body-ui font-medium">Dodaj zdjęcie</span>
        </label>
      )}
      <input
        id={inputId}
        type="file"
        accept="image/jpeg,image/png"
        aria-label="Plik zdjęcia"
        aria-describedby={error ? `${inputId}-error` : undefined}
        className="sr-only"
        onChange={pick}
      />
      {error && (
        <p id={`${inputId}-error`} role="alert" className="text-label text-danger-fg">
          {error}
        </p>
      )}
    </div>
  )
}
