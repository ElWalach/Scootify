import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { useSendContact } from '../../api/catalog'
import { ApiError } from '../../api/client'
import { Button, Field, TextareaField } from '../../components/ui'

/** Mirrors the backend validation of `POST /api/contact` (values are trimmed there too). */
export const contactSchema = z.object({
  imie: z.string().trim().min(1, 'Podaj imię.').max(80, 'Imię może mieć maksymalnie 80 znaków.'),
  email: z
    .string()
    .trim()
    .min(1, 'Podaj adres e-mail.')
    .max(120, 'Adres e-mail może mieć maksymalnie 120 znaków.')
    .pipe(z.email('Podaj poprawny adres e-mail.')),
  wiadomosc: z
    .string()
    .trim()
    .min(10, 'Wiadomość musi mieć co najmniej 10 znaków.')
    .max(2000, 'Wiadomość może mieć maksymalnie 2000 znaków.'),
})

type ContactValues = z.infer<typeof contactSchema>
const FIELDS: (keyof ContactValues)[] = ['imie', 'email', 'wiadomosc']

const SUCCESS = 'Dziękujemy! Wiadomość została wysłana – odpowiemy najszybciej, jak to możliwe.'

/** "Napisz do nas" form; client-side zod validation, server `pola` mapped onto fields. */
export function ContactForm() {
  const send = useSendContact()
  const [success, setSuccess] = useState(false)
  const [formError, setFormError] = useState<string>()
  const {
    register,
    handleSubmit,
    reset,
    setError,
    formState: { errors },
  } = useForm<ContactValues>({
    resolver: zodResolver(contactSchema),
    defaultValues: { imie: '', email: '', wiadomosc: '' },
  })

  const onSubmit = (values: ContactValues) => {
    setSuccess(false)
    setFormError(undefined)
    send.mutate(values, {
      onSuccess: () => {
        reset()
        setSuccess(true)
      },
      onError: (error) => {
        if (!(error instanceof ApiError)) {
          setFormError('Coś poszło nie tak. Spróbuj ponownie.')
          return
        }
        const fieldErrors = FIELDS.filter((name) => error.pola[name])
        for (const name of fieldErrors) setError(name, { message: error.pola[name] })
        // 429 and any other non-field failure: show the server's message above the button.
        if (fieldErrors.length === 0) setFormError(error.komunikat)
      },
    })
  }

  return (
    <form onSubmit={handleSubmit(onSubmit)} noValidate aria-label="Formularz kontaktowy">
      <div className="flex flex-col gap-4">
        <Field
          label="Imię"
          placeholder="Jan Kowalski"
          autoComplete="name"
          error={errors.imie?.message}
          {...register('imie')}
        />
        <Field
          label="E-mail"
          type="email"
          placeholder="jan@example.com"
          autoComplete="email"
          error={errors.email?.message}
          {...register('email')}
        />
        <TextareaField
          label="Wiadomość"
          placeholder="Opisz swój problem…"
          rows={4}
          error={errors.wiadomosc?.message}
          {...register('wiadomosc')}
        />
        <div aria-live="polite">
          {success && (
            <p role="status" className="bg-success-bg text-success-fg text-body-ui rounded-btn p-3">
              {SUCCESS}
            </p>
          )}
          {formError && (
            <p role="alert" className="bg-danger-bg text-danger-fg text-body-ui rounded-btn p-3">
              {formError}
            </p>
          )}
        </div>
        <Button type="submit" fullWidth loading={send.isPending}>
          Wyślij wiadomość
        </Button>
      </div>
    </form>
  )
}
