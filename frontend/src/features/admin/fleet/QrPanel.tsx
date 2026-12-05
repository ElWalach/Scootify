import QRCode from 'qrcode'
import { useEffect, useState } from 'react'
import { Button, Spinner } from '../../../components/ui'

const escapeHtml = (text: string) => text.replace(/[&<>"']/g, (ch) => `&#${ch.charCodeAt(0)};`)

/** Opens a small print page with the code and calls the print dialog once the image is loaded. */
function printCode(code: string, svgUrl: string) {
  const win = window.open('', '_blank', 'width=420,height=520')
  if (!win) return
  win.document
    .write(`<!doctype html><html lang="pl"><head><meta charset="utf-8"><title>${escapeHtml(code)}</title>
<style>body{margin:0;min-height:100vh;display:flex;flex-direction:column;align-items:center;justify-content:center;font-family:sans-serif}img{width:60mm;height:60mm}p{font-size:16pt;font-weight:700;margin:8px 0 0}</style>
</head><body><img src="${svgUrl}" alt="Kod QR ${escapeHtml(code)}"><p>${escapeHtml(code)}</p></body></html>`)
  win.document.close()
  const img = win.document.querySelector('img')
  const go = () => {
    win.focus()
    win.print()
  }
  if (img?.complete) go()
  else img?.addEventListener('load', go)
}

/** QR code of the scooter's code (`qrcode` → SVG for display, PNG for download). */
export function QrPanel({ code }: { code: string }) {
  const [svg, setSvg] = useState<string>()
  const [failed, setFailed] = useState(false)

  useEffect(() => {
    let active = true
    QRCode.toString(code, { type: 'svg', margin: 1, errorCorrectionLevel: 'M' })
      .then((markup) => active && setSvg(markup))
      .catch(() => active && setFailed(true))
    return () => {
      active = false
    }
  }, [code])

  const svgUrl = svg ? `data:image/svg+xml;charset=utf-8,${encodeURIComponent(svg)}` : undefined

  const download = async () => {
    const png = await QRCode.toDataURL(code, { type: 'image/png', width: 512, margin: 2 })
    const link = document.createElement('a')
    link.href = png
    link.download = `${code}-qr.png`
    link.click()
  }

  return (
    <section
      aria-labelledby="qr-heading"
      className="rounded-card border-line flex flex-col gap-4 border bg-white p-5"
    >
      <h2 id="qr-heading" className="text-h3 text-ink">
        Kod QR
      </h2>
      <div className="flex flex-col items-center gap-3">
        {svgUrl && (
          <img src={svgUrl} alt={`Kod QR ${code}`} className="rounded-btn size-40 bg-white p-1" />
        )}
        {!svgUrl &&
          (failed ? (
            <p className="text-body-ui text-danger-fg">Nie udało się wygenerować kodu QR.</p>
          ) : (
            <Spinner size={24} />
          ))}
        <p className="text-body-ui text-ink font-semibold">{code}</p>
      </div>
      <div className="flex flex-wrap gap-3">
        <Button variant="outline" size="sm" onClick={() => void download()} disabled={!svgUrl}>
          Pobierz PNG
        </Button>
        <Button
          variant="outline"
          size="sm"
          onClick={() => svgUrl && printCode(code, svgUrl)}
          disabled={!svgUrl}
        >
          Drukuj
        </Button>
      </div>
    </section>
  )
}
