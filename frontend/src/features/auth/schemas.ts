import { z } from 'zod'

/** Mirrors the validation rules of `POST /api/auth/login` (docs/api.md). */
export const loginSchema = z.object({
  login: z.string().trim().min(1, 'Podaj e-mail lub login.'),
  haslo: z.string().min(1, 'Podaj hasło.'),
  zapamietaj: z.boolean(),
})
export type LoginForm = z.infer<typeof loginSchema>

/** Mirrors the validation rules of `POST /api/auth/register` (docs/api.md). */
export const registerSchema = z
  .object({
    imieNazwisko: z
      .string()
      .trim()
      .min(3, 'Imię i nazwisko musi mieć od 3 do 80 znaków.')
      .max(80, 'Imię i nazwisko musi mieć od 3 do 80 znaków.'),
    email: z
      .string()
      .trim()
      .max(120, 'E-mail może mieć maksymalnie 120 znaków.')
      .pipe(z.email('Podaj poprawny adres e-mail.')),
    telefon: z
      .string()
      .trim()
      .regex(/^\+?[0-9 ]{9,15}$/, 'Podaj poprawny numer telefonu, np. +48 600 100 200.'),
    haslo: z
      .string()
      .min(12, 'Hasło musi mieć co najmniej 12 znaków.')
      .max(128, 'Hasło może mieć maksymalnie 128 znaków.'),
    haslo2: z.string(),
    akceptacjaRegulaminu: z.boolean().refine((v) => v, 'Musisz zaakceptować regulamin.'),
    zgodaMarketing: z.boolean(),
  })
  .refine((v) => v.haslo === v.haslo2, { path: ['haslo2'], message: 'Hasła nie są takie same.' })
export type RegisterForm = z.infer<typeof registerSchema>
