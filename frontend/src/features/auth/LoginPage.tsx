import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { Link, Navigate, useSearchParams } from 'react-router-dom'
import { useLogin, useMe } from '../../api/auth'
import { ApiError } from '../../api/client'
import { Button, Checkbox, Field, PasswordField } from '../../components/ui'
import { AuthLoading, AuthShell, ErrorBanner } from './AuthShell'
import { resolveRedirect } from './roles'
import { loginSchema } from './schemas'
import type { LoginForm } from './schemas'

export function LoginPage() {
  const [params] = useSearchParams()
  const { data: me, isPending } = useMe()
  const login = useLogin()
  const {
    register,
    handleSubmit,
    setError,
    formState: { errors },
  } = useForm<LoginForm>({
    resolver: zodResolver(loginSchema),
    defaultValues: { login: '', haslo: '', zapamietaj: false },
  })

  if (isPending) return <AuthLoading />
  if (me) return <Navigate to={resolveRedirect(me.rola, params.get('next'))} replace />

  const onSubmit = (values: LoginForm) =>
    login.mutate(values, {
      onError: (error) => {
        if (!(error instanceof ApiError)) return
        for (const [field, message] of Object.entries(error.pola)) {
          if (field === 'login' || field === 'haslo') setError(field, { message })
        }
      },
    })

  const error = login.error
  const fieldErrors = error instanceof ApiError && Object.keys(error.pola).length > 0
  const banner = error && !fieldErrors ? error.message : undefined

  return (
    <AuthShell
      title="Witaj ponownie"
      subtitle="Zaloguj się, aby wypożyczać hulajnogi i zarządzać kontem."
    >
      <form onSubmit={handleSubmit(onSubmit)} noValidate className="flex flex-col gap-5">
        {banner && <ErrorBanner message={banner} />}
        <Field
          label="E-mail lub login"
          autoComplete="username"
          placeholder="jan.kowalski@mail.pl"
          error={errors.login?.message}
          {...register('login')}
        />
        <PasswordField
          label="Hasło"
          autoComplete="current-password"
          placeholder="Twoje hasło"
          error={errors.haslo?.message}
          {...register('haslo')}
        />
        <Checkbox label="Zapamiętaj mnie" {...register('zapamietaj')} />
        <Button type="submit" fullWidth loading={login.isPending}>
          Zaloguj się
        </Button>
      </form>
      <div className="text-muted text-label flex items-center gap-3" aria-hidden>
        <span className="bg-line h-px flex-1" />
        lub
        <span className="bg-line h-px flex-1" />
      </div>
      <Button as={Link} to="/mapa" variant="outline" fullWidth>
        Przeglądaj mapę jako gość
      </Button>
      <p className="text-body-ui text-muted text-center">
        Nie masz konta?{' '}
        <Link to="/rejestracja" className="text-brand font-semibold hover:underline">
          Załóż konto
        </Link>
      </p>
    </AuthShell>
  )
}
