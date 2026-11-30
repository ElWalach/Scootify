import { z } from 'zod'

/** Mirrors the rules of `PATCH /api/me` (same as registration, docs/api.md "My account"). */
export const personalSchema = z.object({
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
})
export type PersonalForm = z.infer<typeof personalSchema>

/** Mirrors `POST /api/me/password`: `nowe` 12–128 chars, `nowe2` equal to `nowe`, `nowe` different from `obecne`. */
export const passwordSchema = z
  .object({
    obecne: z.string().min(1, 'Podaj obecne hasło.'),
    nowe: z
      .string()
      .min(12, 'Nowe hasło musi mieć co najmniej 12 znaków.')
      .max(128, 'Nowe hasło może mieć maksymalnie 128 znaków.'),
    nowe2: z.string(),
  })
  .refine((v) => v.nowe2 === v.nowe, { path: ['nowe2'], message: 'Hasła nie są takie same.' })
  .refine((v) => v.nowe === '' || v.nowe !== v.obecne, {
    path: ['nowe'],
    message: 'Nowe hasło musi różnić się od obecnego.',
  })
export type PasswordForm = z.infer<typeof passwordSchema>
