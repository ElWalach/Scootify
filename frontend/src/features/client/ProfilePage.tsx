import { ChevronRight, CircleHelp, LogOut, Pencil, Wrench } from 'lucide-react'
import { Link, useNavigate } from 'react-router-dom'
import { useLogout, useMe } from '../../api/auth'
import type { User } from '../../api/types'
import { ErrorState, Spinner } from '../../components/ui'
import { NotificationsToggle } from './profile/NotificationsToggle'
import { PasswordForm } from './profile/PasswordForm'
import { PersonalDataForm } from './profile/PersonalDataForm'
import { initialsOf, memberSince } from './profile/format'

/** `/app/profil` – account header, personal data, password, notifications, links and logout (docs/design/screens/client-07-profile.md). */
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
  return <ProfileContent user={me} />
}

function ProfileContent({ user }: { user: User }) {
  const navigate = useNavigate()
  const logout = useLogout()
  const name = user.imieNazwisko ?? user.login
  const since = memberSince(user.utworzono)

  // Leave the guarded route first: clearing the session sets `me` to null, and RequireRole would then redirect to
  // the login page. The logout request still runs after the screen unmounts (the hook's onSettled clears the cache).
  const onLogout = async () => {
    await navigate('/', { replace: true })
    logout.mutate()
  }

  return (
    <div className="flex flex-col gap-6 px-5 pt-6 pb-8 lg:mx-auto lg:grid lg:w-full lg:max-w-5xl lg:grid-cols-2 lg:items-start lg:gap-6 lg:px-8 lg:pt-8">
      <h1 className="text-h2 text-brand lg:col-span-2">Profil</h1>

      <header className="rounded-card border-line flex items-center gap-4 border bg-white p-4 lg:col-span-2">
        <span
          aria-hidden
          className="bg-accent text-brand text-h2 flex size-16 shrink-0 items-center justify-center rounded-full"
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

      <div className="lg:col-span-2">
        <NotificationsToggle />
      </div>

      <nav
        aria-label="Konto"
        className="rounded-card border-line divide-line divide-y border bg-white lg:col-span-2"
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
        onClick={onLogout}
        className="rounded-btn border-danger-fg text-danger-fg hover:bg-danger-bg text-ui flex h-11 w-full items-center justify-center gap-2 border bg-white font-sans transition-colors disabled:opacity-60 lg:col-span-2"
      >
        <LogOut aria-hidden size={18} />
        Wyloguj się
      </button>
    </div>
  )
}
