import { LogOut } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { useLogout, useMe } from '../../api/auth'
import type { User } from '../../api/types'
import { Button, Card, ErrorState, Spinner } from '../../components/ui'

const ROLE_LABEL: Record<User['rola'], string> = {
  klient: 'Klient',
  serwisant: 'Serwisant',
  administrator: 'Administrator',
}

/** `/admin/ustawienia` – account of the logged-in administrator and logout. Placeholder for future settings. */
export default function SettingsPage() {
  const { data: me, isPending, isError, refetch } = useMe()

  if (isPending) {
    return (
      <div className="flex justify-center py-12">
        <Spinner size={32} />
      </div>
    )
  }
  if (isError) {
    return <ErrorState message="Nie udało się pobrać danych konta." onRetry={() => refetch()} />
  }
  // The route guard only renders this page for a logged-in user; a null user is the moment after logout.
  if (!me) return null
  return <SettingsContent user={me} />
}

function SettingsContent({ user }: { user: User }) {
  const navigate = useNavigate()
  const logout = useLogout()

  // Leave the guarded area first: clearing the session would otherwise redirect from here before the page unmounts.
  const onLogout = () => {
    navigate('/logowanie', { replace: true })
    logout.mutate()
  }

  const details: [label: string, value: string | null][] = [
    ['Imię i nazwisko', user.imieNazwisko],
    ['Login', user.login],
    ['E-mail', user.email],
    ['Telefon', user.telefon],
    ['Rola', ROLE_LABEL[user.rola]],
  ]

  return (
    <div className="flex flex-col gap-6">
      <header className="flex flex-col gap-1">
        <h1 className="text-h2 text-brand">Ustawienia</h1>
        <p className="text-body-ui text-muted">Twoje konto administratora</p>
      </header>

      <Card className="flex flex-col gap-5">
        <h2 className="text-h3 text-ink">Konto</h2>
        <dl className="grid gap-4 sm:grid-cols-2">
          {details.map(([label, value]) => (
            <div key={label} className="flex flex-col gap-1">
              <dt className="text-label text-muted">{label}</dt>
              <dd className="text-body-ui text-ink break-words">{value ?? '—'}</dd>
            </div>
          ))}
        </dl>
      </Card>

      <Card className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex flex-col gap-1">
          <h2 className="text-h3 text-ink">Sesja</h2>
          <p className="text-body-ui text-muted">Wylogowanie zakończy sesję w tej przeglądarce.</p>
        </div>
        <Button variant="outline" onClick={onLogout} disabled={logout.isPending}>
          <LogOut aria-hidden size={18} />
          Wyloguj się
        </Button>
      </Card>
    </div>
  )
}
