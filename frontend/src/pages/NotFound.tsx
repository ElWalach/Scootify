import { Link } from 'react-router-dom'
import { Button } from '../components/ui'

export function NotFound() {
  return (
    <main className="bg-surface flex min-h-dvh flex-col items-center justify-center gap-4 px-4 text-center">
      <p className="text-h1 text-brand">404</p>
      <h1 className="text-h3 text-ink">Nie znaleziono strony</h1>
      <p className="text-body text-muted">
        Adres, który otworzyłeś, nie istnieje lub został przeniesiony.
      </p>
      <Button as={Link} to="/">
        Wróć na stronę główną
      </Button>
    </main>
  )
}
