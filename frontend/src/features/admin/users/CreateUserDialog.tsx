import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { useCreateAdminUser } from '../../../api/admin/users'
import { ApiError } from '../../../api/client'
import type { Rola } from '../../../api/types'
import { Button, Field, Modal, PasswordField, SelectField } from '../../../components/ui'
import { createUserSchema } from './schemas'
import type { CreateUserForm } from './schemas'
import { ROLE_LABEL, displayName, errorMessage } from './utils'

const FIELDS = [
  'imieNazwisko',
  'email',
  'telefon',
  'haslo',
  'rola',
] as const satisfies readonly (keyof CreateUserForm)[]
const ROLES: Rola[] = ['klient', 'serwisant', 'administrator']

type CreateUserDialogProps = {
  onClose: () => void
  /** Called with the notice to show after the account was created; the parent closes the dialog. */
  onCreated: (message: string) => void
}

/** "Dodaj użytkownika" (Figma admin-06): creates an account of any role, e.g. a service technician. */
export function CreateUserDialog({ onClose, onCreated }: CreateUserDialogProps) {
  const create = useCreateAdminUser()
  const {
    register,
    handleSubmit,
    setError,
    formState: { errors },
  } = useForm<CreateUserForm>({
    resolver: zodResolver(createUserSchema),
    defaultValues: { imieNazwisko: '', email: '', telefon: '', haslo: '', rola: 'serwisant' },
  })

  const onSubmit = (values: CreateUserForm) =>
    create.mutate(values, {
      onSuccess: (user) => onCreated(`Dodano konto: ${displayName(user)}.`),
      onError: (error) => {
        if (!(error instanceof ApiError)) return
        for (const field of FIELDS) {
          const message = error.pola[field]
          if (message) setError(field, { message })
        }
      },
    })

  // Field errors (400 WALIDACJA, 409 KONFLIKT on e-mail) sit under their inputs; anything else goes to a banner.
  const apiError = create.error instanceof ApiError ? create.error : null
  const onField = apiError !== null && FIELDS.some((field) => apiError.pola[field])
  const banner = create.error && !onField ? errorMessage(create.error) : null

  return (
    <Modal open onClose={onClose} title="Dodaj użytkownika">
      <form onSubmit={handleSubmit(onSubmit)} noValidate className="flex flex-col gap-4">
        {banner && (
          <p role="alert" className="text-body-ui text-danger-fg">
            {banner}
          </p>
        )}
        <Field
          label="Imię i nazwisko"
          autoComplete="off"
          placeholder="Piotr Serwis"
          error={errors.imieNazwisko?.message}
          {...register('imieNazwisko')}
        />
        <Field
          label="E-mail"
          type="email"
          autoComplete="off"
          placeholder="piotr@example.com"
          error={errors.email?.message}
          {...register('email')}
        />
        <Field
          label="Telefon"
          type="tel"
          autoComplete="off"
          placeholder="+48 600 700 800"
          error={errors.telefon?.message}
          {...register('telefon')}
        />
        <PasswordField
          label="Hasło"
          autoComplete="new-password"
          hint="Min. 12 znaków"
          error={errors.haslo?.message}
          {...register('haslo')}
        />
        <SelectField label="Rola" error={errors.rola?.message} {...register('rola')}>
          {ROLES.map((value) => (
            <option key={value} value={value}>
              {ROLE_LABEL[value]}
            </option>
          ))}
        </SelectField>
        <div className="flex justify-end gap-3 pt-2">
          <Button variant="outline" onClick={onClose}>
            Anuluj
          </Button>
          <Button type="submit" loading={create.isPending}>
            Dodaj konto
          </Button>
        </div>
      </form>
    </Modal>
  )
}
