import { z } from 'zod'

/** Mirrors the rules of `POST /api/admin/users` (same as registration, docs/api.md "Admin – users"). */
export const createUserSchema = z.object({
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
  rola: z.enum(['klient', 'serwisant', 'administrator'], { error: 'Wybierz rolę.' }),
})
export type CreateUserForm = z.infer<typeof createUserSchema>
