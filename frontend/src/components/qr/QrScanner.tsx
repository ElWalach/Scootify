import clsx from 'clsx'
import type { Html5Qrcode } from 'html5-qrcode'
import { useEffect, useId, useRef, useState } from 'react'

/** Side of the square the decoder looks at, in CSS pixels of the viewfinder. */
const SCAN_BOX = 200

/**
 * Friendly text for a camera that cannot be started, based on the browser error (`NotAllowedError`, `NotFoundError`,
 * or a plain string from `html5-qrcode`). Every message points at the manual fallback.
 */
export function cameraErrorMessage(cause: unknown): string {
  const text = cause instanceof Error ? `${cause.name} ${cause.message}` : String(cause)
  if (/NotAllowed|Permission|denied/i.test(text)) {
    return 'Brak dostępu do aparatu. Zezwól na użycie kamery w ustawieniach przeglądarki albo wpisz ID ręcznie.'
  }
  if (/NotFound|device not found|no camera|Overconstrained/i.test(text)) {
    return 'Nie znaleziono kamery w tym urządzeniu. Wpisz ID ręcznie.'
  }
  return 'Nie udało się uruchomić skanera. Wpisz ID ręcznie.'
}

export type QrScannerProps = {
  /** Called with the decoded text every time the camera recognises a code. */
  onDecode: (text: string) => void
  /** `false` releases the camera (e.g. while a result is shown). Default `true`. */
  active?: boolean
  className?: string
}

/**
 * Reusable camera viewfinder with a QR decoder (`html5-qrcode`, loaded on first use). Shows the frame and corner
 * brackets; if the camera is denied or missing it says so in the frame, and the parent offers the manual code entry.
 */
export function QrScanner({ onDecode, active = true, className }: QrScannerProps) {
  return (
    <div
      role="region"
      aria-label="Wizjer skanera kodów QR"
      className={clsx(
        'rounded-card relative mx-auto aspect-square w-full max-w-[260px] overflow-hidden bg-white/10',
        className,
      )}
    >
      {active ? <Camera onDecode={onDecode} /> : <Paused />}
      <Frame />
    </div>
  )
}

/** Mounted only while the camera should run: unmounting stops the scanner and frees the camera. */
function Camera({ onDecode }: { onDecode: (text: string) => void }) {
  // html5-qrcode finds its video container by id; React's useId contains characters that are not safe there.
  const elementId = `qr-scanner-${useId().replace(/[^a-zA-Z0-9_-]/g, '')}`
  const [error, setError] = useState<string | null>(null)
  const onDecodeRef = useRef(onDecode)

  useEffect(() => {
    onDecodeRef.current = onDecode
  }, [onDecode])

  useEffect(() => {
    let cancelled = false
    let scanner: Html5Qrcode | null = null

    // stop() rejects when the scanner is not running (e.g. still starting); the camera is then released after start.
    const release = async (instance: Html5Qrcode) => {
      try {
        await instance.stop()
      } catch {
        // not running
      }
      try {
        instance.clear()
      } catch {
        // the container is already gone
      }
    }

    const start = async () => {
      try {
        const { Html5Qrcode: Scanner } = await import('html5-qrcode')
        if (cancelled) return
        const instance = new Scanner(elementId)
        scanner = instance
        await instance.start(
          { facingMode: 'environment' },
          { fps: 10, qrbox: { width: SCAN_BOX, height: SCAN_BOX }, aspectRatio: 1 },
          (text) => {
            if (!cancelled) onDecodeRef.current(text)
          },
          () => undefined, // "no code in this frame" – not an error for the user
        )
        if (cancelled) await release(instance)
      } catch (cause) {
        if (!cancelled) setError(cameraErrorMessage(cause))
      }
    }

    void start()
    return () => {
      cancelled = true
      if (scanner) void release(scanner)
    }
  }, [elementId])

  return (
    <>
      <div
        id={elementId}
        className="absolute inset-0 overflow-hidden [&_video]:size-full [&_video]:object-cover"
      />
      {error && (
        <p
          role="alert"
          className="bg-ink/85 text-body-ui absolute inset-0 flex items-center justify-center p-6 text-center text-white"
        >
          {error}
        </p>
      )}
    </>
  )
}

function Paused() {
  return (
    <p className="text-body-ui absolute inset-0 flex items-center justify-center p-6 text-center text-white/70">
      Aparat wstrzymany
    </p>
  )
}

/** Corner brackets and the scan line, as in the design. Purely decorative. */
function Frame() {
  return (
    <div aria-hidden className="pointer-events-none absolute inset-0">
      <span className="border-accent rounded-tl-card absolute top-2 left-2 size-14 border-t-4 border-l-4" />
      <span className="border-accent rounded-tr-card absolute top-2 right-2 size-14 border-t-4 border-r-4" />
      <span className="border-accent rounded-bl-card absolute bottom-2 left-2 size-14 border-b-4 border-l-4" />
      <span className="border-accent rounded-br-card absolute right-2 bottom-2 size-14 border-r-4 border-b-4" />
      <span className="bg-accent absolute inset-x-8 top-1/2 h-0.5" />
    </div>
  )
}
