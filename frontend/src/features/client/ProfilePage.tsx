import { ChevronRight, CircleHelp, LogOut, Pencil, Wrench } from 'lucide-react'
import { Link, useNavigate } from 'react-router-dom'
import type { MeWithNotifications } from '../../api/account'
import { useLogout, useMe } from '../../api/auth'
import { ErrorState, Spinner } from '../../components/ui'
import { NotificationsToggle } from './profile/NotificationsToggle'
import { PasswordForm } from './profile/PasswordForm'
import { PersonalDataForm } from './profile/PersonalDataForm'
import { initialsOf, memberSince } from './profile/format'

/** `/app/profil` – account header, personal data, password, notifications, links and logout (spec K-7). */
export default function ProfilePage() {
  const { data: me, isPending, isError, refetch } = useMe()

  if (isPending) {
    return (
      <div className="flex justify-center py-12">
        <Spinner size={32} />
      </div>
    )
  }
  if (isError) {
    return <ErrorState message="Nie udało się pobrać profilu." onRetry={() => refetch()} />
  }
  // The route guard only renders this page for a logged-in user; a null user is the moment after logout.
  if (!me) return null
  return <ProfileContent user={me as MeWithNotifications} />
}

function ProfileContent({ user }: { user: MeWithNotifications }) {
  const navigate = useNavigate()
  const logout = useLogout()
  const name = user.imieNazwisko ?? user.login
  const since = memberSince(user.utworzono)

  return (
    <div className="flex flex-col gap-6 px-5 pt-6 pb-8">
      <h1 className="text-h2 text-brand">Profil</h1>

      <header className="rounded-card border-line flex items-center gap-4 border bg-white p-4">
        <span
          aria-hidden
          className="bg-accent text-brand font-display flex size-16 shrink-0 items-center justify-center rounded-full text-[1.625rem] font-bold"
        >
          {initialsOf(user.imieNazwisko, user.login)}
        </span>
        <div className="flex min-w-0 flex-1 flex-col">
          <h2 className="text-h3 text-ink truncate">{name}</h2>
          <p className="text-body-ui text-muted truncate">{user.email ?? user.login}</p>
          {since && <p className="text-label text-muted">{since}</p>}
        </div>
        <button
          type="button"
          aria-label="Edytuj dane"
          onClick={() => document.getElementById('profil-imie')?.focus()}
          className="bg-surface text-ink flex size-9 shrink-0 items-center justify-center rounded-full"
        >
          <Pencil aria-hidden size={16} />
        </button>
      </header>

      <section aria-labelledby="dane-heading" className="flex flex-col gap-4">
        <h2 id="dane-heading" className="text-h3 text-ink">
          Dane osobowe
        </h2>
        <PersonalDataForm user={user} />
      </section>

      <section aria-labelledby="haslo-heading" className="flex flex-col gap-4">
        <h2 id="haslo-heading" className="text-h3 text-ink">
          Zmiana hasła
        </h2>
        <PasswordForm />
      </section>

      <NotificationsToggle enabled={user.powiadomienia ?? true} />

      <nav
        aria-label="Konto"
        className="rounded-card border-line divide-line divide-y border bg-white"
      >
        <Link
          to="/app/zgloszenia"
          className="text-ink hover:bg-surface flex h-11 items-center gap-3 px-4"
        >
          <Wrench aria-hidden size={20} className="text-brand" />
          <span className="text-ui flex-1">Moje zgłoszenia</span>
          <ChevronRight aria-hidden size={18} className="text-muted" />
        </Link>
        <Link to="/pomoc" className="text-ink hover:bg-surface flex h-11 items-center gap-3 px-4">
          <CircleHelp aria-hidden size={20} className="text-brand" />
          <span className="text-ui flex-1">Pomoc i regulamin</span>
          <ChevronRight aria-hidden size={18} className="text-muted" />
        </Link>
      </nav>

      <button
        type="button"
        disabled={logout.isPending}
        onClick={() =>
          logout.mutate(undefined, { onSettled: () => navigate('/', { replace: true }) })
        }
        className="rounded-btn border-danger-fg text-danger-fg hover:bg-danger-bg text-ui flex h-11 w-full items-center justify-center gap-2 border bg-white font-sans transition-colors disabled:opacity-60"
      >
        <LogOut aria-hidden size={18} />
        Wyloguj się
      </button>
    </div>
  )
}
