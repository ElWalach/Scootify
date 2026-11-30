import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { Link, Navigate } from 'react-router-dom'
import { useMe, useRegister } from '../../api/auth'
import { ApiError } from '../../api/client'
import { Button, Checkbox, Field, PasswordField } from '../../components/ui'
import { AuthLoading, AuthShell, ErrorBanner } from './AuthShell'
import { resolveRedirect } from './roles'
import { registerSchema } from './schemas'
import type { RegisterForm } from './schemas'

const FIELDS = [
  'imieNazwisko',
  'email',
  'telefon',
  'haslo',
  'haslo2',
  'akceptacjaRegulaminu',
  'zgodaMarketing',
] as const satisfies readonly (keyof RegisterForm)[]

export function RegisterPage() {
  const { data: me, isPending } = useMe()
  const registerUser = useRegister()
  const {
    register,
    handleSubmit,
    setError,
    formState: { errors },
  } = useForm<RegisterForm>({
    resolver: zodResolver(registerSchema),
    defaultValues: {
      imieNazwisko: '',
      email: '',
      telefon: '',
      haslo: '',
      haslo2: '',
      akceptacjaRegulaminu: false,
      zgodaMarketing: false,
    },
  })

  if (isPending) return <AuthLoading />
  if (me) return <Navigate to={resolveRedirect(me.rola, null)} replace />

  const onSubmit = (values: RegisterForm) =>
    registerUser.mutate(values, {
      onError: (error) => {
        if (!(error instanceof ApiError)) return
        for (const field of FIELDS) {
          const message = error.pola[field]
          if (message) setError(field, { message })
        }
      },
    })

  const error = registerUser.error
  const mapped = error instanceof ApiError && FIELDS.some((field) => error.pola[field])
  const banner = error && !mapped ? error.message : undefined

  return (
    <AuthShell title="Załóż konto" subtitle="Dołącz do Scootify i jedź już za kilka minut.">
      <form onSubmit={handleSubmit(onSubmit)} noValidate className="flex flex-col gap-4">
        {banner && <ErrorBanner message={banner} />}
        <Field
          label="Imię i nazwisko"
          autoComplete="name"
          placeholder="Jan Kowalski"
          error={errors.imieNazwisko?.message}
          {...register('imieNazwisko')}
        />
        <Field
          label="E-mail"
          type="email"
          autoComplete="email"
          placeholder="jan.kowalski@mail.pl"
          error={errors.email?.message}
          {...register('email')}
        />
        <Field
          label="Telefon"
          type="tel"
          autoComplete="tel"
          placeholder="+48 600 100 200"
          error={errors.telefon?.message}
          {...register('telefon')}
        />
        <PasswordField
          label="Hasło"
          autoComplete="new-password"
          placeholder="Min. 12 znaków"
          error={errors.haslo?.message}
          {...register('haslo')}
        />
        <PasswordField
          label="Powtórz hasło"
          autoComplete="new-password"
          error={errors.haslo2?.message}
          {...register('haslo2')}
        />
        <Checkbox
          label={
            <>
              Akceptuję{' '}
              <Link to="/pomoc#regulamin" className="text-brand font-semibold hover:underline">
                regulamin
              </Link>{' '}
              i{' '}
              <Link
                to="/pomoc#polityka-prywatnosci"
                className="text-brand font-semibold hover:underline"
              >
                politykę prywatności
              </Link>
            </>
          }
          error={errors.akceptacjaRegulaminu?.message}
          {...register('akceptacjaRegulaminu')}
        />
        <Checkbox label="Chcę otrzymywać informacje o promocjach" {...register('zgodaMarketing')} />
        <Button type="submit" fullWidth loading={registerUser.isPending}>
          Utwórz konto
        </Button>
      </form>
      <p className="text-body-ui text-muted text-center">
        Masz już konto?{' '}
        <Link to="/logowanie" className="text-brand font-semibold hover:underline">
          Zaloguj się
        </Link>
      </p>
    </AuthShell>
  )
}
