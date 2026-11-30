import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { useChangePassword } from '../../../api/account'
import { ApiError } from '../../../api/client'
import { Button, PasswordField } from '../../../components/ui'
import { passwordSchema } from './schemas'
import type { PasswordForm as PasswordValues } from './schemas'

const FIELDS = ['obecne', 'nowe', 'nowe2'] as const

/**
 * "Zmiana hasła" – `POST /api/me/password`. The three inputs are cleared after success and never stored anywhere
 * else (no logging, no storage). Wrong current password comes back as `pola.obecne` and lands on that field.
 */
export function PasswordForm() {
  const change = useChangePassword()
  const [done, setDone] = useState(false)
  const {
    register,
    handleSubmit,
    reset,
    setError,
    formState: { errors },
  } = useForm<PasswordValues>({
    resolver: zodResolver(passwordSchema),
    defaultValues: { obecne: '', nowe: '', nowe2: '' },
  })

  const onSubmit = (values: PasswordValues) => {
    setDone(false)
    change.mutate(
      { obecne: values.obecne, nowe: values.nowe, nowe2: values.nowe2 },
      {
        onSuccess: () => {
          reset({ obecne: '', nowe: '', nowe2: '' })
          setDone(true)
        },
        onError: (error) => {
          if (!(error instanceof ApiError)) return
          for (const field of FIELDS) {
            const message = error.pola[field]
            if (message) setError(field, { type: 'server', message })
          }
        },
      },
    )
  }

  const error = change.error
  const fieldErrors = error instanceof ApiError && FIELDS.some((f) => error.pola[f])
  const banner = error && !fieldErrors ? error.message : undefined

  return (
    <form onSubmit={handleSubmit(onSubmit)} noValidate className="flex flex-col gap-4">
      {banner && (
        <p role="alert" className="rounded-btn bg-danger-bg text-body-ui text-danger-fg px-4 py-3">
          {banner}
        </p>
      )}
      <PasswordField
        label="Obecne hasło"
        autoComplete="current-password"
        error={errors.obecne?.message}
        {...register('obecne')}
      />
      <PasswordField
        label="Nowe hasło"
        hint="Min. 12 znaków."
        autoComplete="new-password"
        error={errors.nowe?.message}
        {...register('nowe')}
      />
      <PasswordField
        label="Powtórz nowe hasło"
        autoComplete="new-password"
        error={errors.nowe2?.message}
        {...register('nowe2')}
      />
      <div className="flex items-center gap-3">
        <Button type="submit" loading={change.isPending}>
          Zmień hasło
        </Button>
        {done && (
          <p role="status" className="text-label text-success-fg">
            Hasło zostało zmienione.
          </p>
        )}
      </div>
    </form>
  )
}
