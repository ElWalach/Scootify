import clsx from 'clsx'
import { X } from 'lucide-react'
import { useEffect, useId, useRef } from 'react'
import type { ReactNode } from 'react'

type ModalProps = {
  open: boolean
  onClose: () => void
  title: string
  children: ReactNode
  className?: string
}

/**
 * Controlled modal on top of the native `<dialog>`: the browser provides the focus trap, inert background and
 * Esc handling. Esc, the close button and a backdrop click all call `onClose`; the parent flips `open`.
 */
export function Modal({ open, onClose, title, children, className }: ModalProps) {
  const ref = useRef<HTMLDialogElement>(null)
  const titleId = useId()

  useEffect(() => {
    const dialog = ref.current
    if (!dialog) return
    if (open && !dialog.open) dialog.showModal()
    if (!open && dialog.open) dialog.close()
  }, [open])

  // Backdrop click: the click lands on the <dialog> itself (outside its padding box content).
  useEffect(() => {
    const dialog = ref.current
    if (!dialog) return
    const onClick = (e: MouseEvent) => {
      if (e.target === dialog) onClose()
    }
    dialog.addEventListener('click', onClick)
    return () => dialog.removeEventListener('click', onClick)
  }, [onClose])

  return (
    <dialog
      ref={ref}
      aria-labelledby={titleId}
      onCancel={(e) => {
        e.preventDefault()
        onClose()
      }}
      onClose={() => open && onClose()}
      className={clsx(
        'rounded-card backdrop:bg-ink/50 m-auto w-[calc(100%-2.5rem)] max-w-md bg-white p-6 shadow-xl',
        className,
      )}
    >
      <div className="mb-4 flex items-start justify-between gap-4">
        <h2 id={titleId} className="text-h3 text-brand">
          {title}
        </h2>
        <button
          type="button"
          aria-label="Zamknij"
          onClick={onClose}
          className="text-muted hover:text-ink rounded-btn -m-2 p-2"
        >
          <X aria-hidden size={20} />
        </button>
      </div>
      {open && children}
    </dialog>
  )
}
