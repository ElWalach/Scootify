import clsx from 'clsx'
import { Eye, EyeOff } from 'lucide-react'
import { useId, useState } from 'react'
import type { ComponentPropsWithRef, ReactNode } from 'react'

type FieldBase = { label: string; hint?: string; error?: string }

const CONTROL =
  'w-full rounded-btn border border-line bg-white px-3 text-body-ui text-ink placeholder:text-muted ' +
  'focus-visible:border-brand disabled:bg-surface disabled:text-muted aria-[invalid=true]:border-danger-fg'

/** Wires label, hint and error to a control through id / aria-describedby / aria-invalid. */
function useFieldWiring(
  idProp: string | undefined,
  { hint, error }: Pick<FieldBase, 'hint' | 'error'>,
) {
  const generated = useId()
  const id = idProp ?? generated
  const hintId = hint ? `${id}-hint` : undefined
  const errorId = error ? `${id}-error` : undefined
  const describedBy = [errorId, hintId].filter(Boolean).join(' ') || undefined
  return {
    id,
    hintId,
    errorId,
    control: { id, 'aria-invalid': error ? true : undefined, 'aria-describedby': describedBy },
  }
}

type ShellProps = FieldBase & {
  id: string
  hintId?: string
  errorId?: string
  className?: string
  children: ReactNode
}

function FieldShell({ label, hint, error, id, hintId, errorId, className, children }: ShellProps) {
  return (
    <div className={clsx('flex flex-col gap-1.5', className)}>
      <label htmlFor={id} className="text-label text-ink">
        {label}
      </label>
      {children}
      {hint && (
        <p id={hintId} className="text-label text-muted">
          {hint}
        </p>
      )}
      {error && (
        <p id={errorId} role="alert" className="text-label text-danger-fg">
          {error}
        </p>
      )}
    </div>
  )
}

export type FieldProps = FieldBase &
  Omit<ComponentPropsWithRef<'input'>, 'children'> & {
    adornment?: ReactNode
    wrapperClassName?: string
  }

/** Text input with label, hint and error. `ref` + `name` + `onChange` make it work with react-hook-form `register`. */
export function Field({
  label,
  hint,
  error,
  adornment,
  wrapperClassName,
  className,
  id: idProp,
  ...input
}: FieldProps) {
  const { id, hintId, errorId, control } = useFieldWiring(idProp, { hint, error })
  return (
    <FieldShell {...{ label, hint, error, id, hintId, errorId }} className={wrapperClassName}>
      <div className="relative">
        <input
          {...input}
          {...control}
          className={clsx(CONTROL, 'h-11', adornment && 'pr-11', className)}
        />
        {adornment && (
          <div className="absolute inset-y-0 right-1 flex items-center">{adornment}</div>
        )}
      </div>
    </FieldShell>
  )
}

export type SelectFieldProps = FieldBase & ComponentPropsWithRef<'select'>

export function SelectField({
  label,
  hint,
  error,
  className,
  id: idProp,
  children,
  ...select
}: SelectFieldProps) {
  const { id, hintId, errorId, control } = useFieldWiring(idProp, { hint, error })
  return (
    <FieldShell {...{ label, hint, error, id, hintId, errorId }}>
      <select {...select} {...control} className={clsx(CONTROL, 'h-11', className)}>
        {children}
      </select>
    </FieldShell>
  )
}

export type TextareaFieldProps = FieldBase & ComponentPropsWithRef<'textarea'>

export function TextareaField({
  label,
  hint,
  error,
  className,
  id: idProp,
  ...area
}: TextareaFieldProps) {
  const { id, hintId, errorId, control } = useFieldWiring(idProp, { hint, error })
  return (
    <FieldShell {...{ label, hint, error, id, hintId, errorId }}>
      <textarea {...area} {...control} className={clsx(CONTROL, 'min-h-24 py-2', className)} />
    </FieldShell>
  )
}

export type PasswordFieldProps = Omit<FieldProps, 'type' | 'adornment'>

export function PasswordField(props: PasswordFieldProps) {
  const [visible, setVisible] = useState(false)
  const Icon = visible ? EyeOff : Eye
  return (
    <Field
      {...props}
      type={visible ? 'text' : 'password'}
      adornment={
        <button
          type="button"
          aria-label={visible ? 'Ukryj hasło' : 'Pokaż hasło'}
          aria-pressed={visible}
          onClick={() => setVisible((v) => !v)}
          className="text-muted hover:text-ink rounded-btn flex size-9 items-center justify-center"
        >
          <Icon aria-hidden size={18} />
        </button>
      }
    />
  )
}

export type CheckboxProps = Omit<ComponentPropsWithRef<'input'>, 'type'> & {
  label: ReactNode
  error?: string
}

export function Checkbox({ label, error, className, ...input }: CheckboxProps) {
  const id = useId()
  const errorId = error ? `${id}-error` : undefined
  return (
    <div className="flex flex-col gap-1">
      <label className={clsx('text-body-ui text-ink flex items-start gap-2', className)}>
        <input
          type="checkbox"
          {...input}
          aria-invalid={error ? true : undefined}
          aria-describedby={errorId}
          className="accent-brand mt-0.5 size-4 shrink-0"
        />
        <span>{label}</span>
      </label>
      {error && (
        <p id={errorId} role="alert" className="text-label text-danger-fg">
          {error}
        </p>
      )}
    </div>
  )
}
