import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { useUpdateProfile } from '../../../api/account'
import { ApiError } from '../../../api/client'
import type { User } from '../../../api/types'
import { Button, Field } from '../../../components/ui'
import { personalSchema } from './schemas'
import type { PersonalForm } from './schemas'

const FIELDS = ['imieNazwisko', 'email', 'telefon'] as const

/** "Dane osobowe" – `PATCH /api/me`. Server field errors land on their field; the cache is updated on success. */
export function PersonalDataForm({ user }: { user: User }) {
  const update = useUpdateProfile()
  const [saved, setSaved] = useState(false)
  const {
    register,
    handleSubmit,
    reset,
    setError,
    formState: { errors },
  } = useForm<PersonalForm>({
    resolver: zodResolver(personalSchema),
    defaultValues: {
      imieNazwisko: user.imieNazwisko ?? '',
      email: user.email ?? '',
      telefon: user.telefon ?? '',
    },
  })

  const onSubmit = (values: PersonalForm) => {
    setSaved(false)
    update.mutate(values, {
      onSuccess: (answer) => {
        // Reset with the server's answer: it trims and lower-cases the e-mail, the typed values may differ.
        reset({
          imieNazwisko: answer.imieNazwisko ?? '',
          email: answer.email ?? '',
          telefon: answer.telefon ?? '',
        })
        setSaved(true)
      },
      onError: (error) => {
        if (!(error instanceof ApiError)) return
        for (const field of FIELDS) {
          const message = error.pola[field]
          if (message) setError(field, { type: 'server', message })
        }
      },
    })
  }

  const error = update.error
  const fieldErrors = error instanceof ApiError && FIELDS.some((f) => error.pola[f])
  const banner = error && !fieldErrors ? error.message : undefined

  return (
    <form onSubmit={handleSubmit(onSubmit)} noValidate className="flex flex-col gap-4">
      {banner && (
        <p role="alert" className="rounded-btn bg-danger-bg text-body-ui text-danger-fg px-4 py-3">
          {banner}
        </p>
      )}
      <Field
        id="profil-imie"
        label="Imię i nazwisko"
        autoComplete="name"
        error={errors.imieNazwisko?.message}
        {...register('imieNazwisko')}
      />
      <Field
        label="E-mail"
        type="email"
        autoComplete="email"
        error={errors.email?.message}
        {...register('email')}
      />
      <Field
        label="Telefon"
        type="tel"
        autoComplete="tel"
        error={errors.telefon?.message}
        {...register('telefon')}
      />
      <div className="flex items-center gap-3">
        <Button type="submit" loading={update.isPending}>
          Zapisz zmiany
        </Button>
        {saved && (
          <p role="status" className="text-label text-success-fg">
            Dane zostały zapisane.
          </p>
        )}
      </div>
    </form>
  )
}
