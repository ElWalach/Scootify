import { ChevronLeft } from 'lucide-react'
import { Link } from 'react-router-dom'

/** Back arrow + page title row shared by the report screens (`client-08`). */
export function ReportsHeader({ title, backTo = '/app' }: { title: string; backTo?: string }) {
  return (
    <header className="flex items-center gap-3">
      <Link
        to={backTo}
        aria-label="Wróć"
        className="bg-surface text-ink flex size-9 shrink-0 items-center justify-center rounded-full"
      >
        <ChevronLeft aria-hidden size={18} />
      </Link>
      <h1 className="text-h3 font-display text-brand">{title}</h1>
    </header>
  )
}
