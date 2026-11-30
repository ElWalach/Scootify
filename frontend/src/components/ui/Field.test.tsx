import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useForm } from 'react-hook-form'
import { describe, expect, it } from 'vitest'
import { Checkbox, Field, PasswordField, SelectField, TextareaField } from './Field'

describe('Field', () => {
  it('labels the input and wires the hint', () => {
    render(<Field label="E-mail" hint="Użyjemy go do logowania" />)
    const input = screen.getByLabelText('E-mail')
    expect(input).not.toHaveAttribute('aria-invalid')
    expect(input).toHaveAccessibleDescription('Użyjemy go do logowania')
  })

  it('marks the input invalid and describes it with the error', () => {
    render(<Field label="E-mail" hint="Podpowiedź" error="Podaj poprawny adres" />)
    const input = screen.getByLabelText('E-mail')
    expect(input).toHaveAttribute('aria-invalid', 'true')
    expect(input).toHaveAccessibleDescription('Podaj poprawny adres Podpowiedź')
    expect(screen.getByRole('alert')).toHaveTextContent('Podaj poprawny adres')
  })

  it('works with react-hook-form register', async () => {
    let submitted: unknown
    function Form() {
      const { register, handleSubmit } = useForm<{ login: string }>()
      return (
        <form onSubmit={handleSubmit((v) => (submitted = v))}>
          <Field label="Login" {...register('login')} />
          <button>Wyślij</button>
        </form>
      )
    }
    render(<Form />)
    await userEvent.type(screen.getByLabelText('Login'), 'anna')
    await userEvent.click(screen.getByRole('button', { name: 'Wyślij' }))
    expect(submitted).toEqual({ login: 'anna' })
  })

  it('supports select and textarea controls', () => {
    render(
      <>
        <SelectField label="Strefa" error="Wybierz strefę">
          <option>A</option>
        </SelectField>
        <TextareaField label="Opis" />
      </>,
    )
    expect(screen.getByLabelText('Strefa')).toHaveAttribute('aria-invalid', 'true')
    expect(screen.getByLabelText('Opis').tagName).toBe('TEXTAREA')
  })
})

describe('PasswordField', () => {
  it('toggles password visibility', async () => {
    render(<PasswordField label="Hasło" />)
    const input = screen.getByLabelText('Hasło')
    expect(input).toHaveAttribute('type', 'password')
    await userEvent.click(screen.getByRole('button', { name: 'Pokaż hasło' }))
    expect(input).toHaveAttribute('type', 'text')
    await userEvent.click(screen.getByRole('button', { name: 'Ukryj hasło' }))
    expect(input).toHaveAttribute('type', 'password')
  })
})

describe('Checkbox', () => {
  it('toggles through its label and shows an error', async () => {
    render(<Checkbox label="Akceptuję regulamin" error="Wymagane" />)
    const box = screen.getByRole('checkbox', { name: 'Akceptuję regulamin' })
    await userEvent.click(screen.getByText('Akceptuję regulamin'))
    expect(box).toBeChecked()
    expect(box).toHaveAccessibleDescription('Wymagane')
  })
})
