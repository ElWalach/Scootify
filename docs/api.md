# Scootify REST API

Contract for every `/api/*` endpoint. Conventions below are binding for all endpoints (see also
`docs/architecture.md` §2). Every new or changed endpoint is documented here in the same PR.

## Conventions

**Base URL** – `http://<host>:8080/scootify/api` (Tomcat context `/scootify`, base path `/api`).
In dev the Vite server proxies `/api` to Tomcat.

**Format** – JSON, UTF-8. Request bodies need `Content-Type: application/json` (file uploads: `multipart/form-data`);
otherwise `400 WALIDACJA`. Field names and query parameters are Polish camelCase (`kodQr`, `strona`, `liczba`).
Times are ISO strings `yyyy-MM-dd'T'HH:mm:ss` (local time), money is PLN with 2 decimals. `null` values are
serialised explicitly. Success statuses: `200` read/update, `201` + body on create, `204` empty success.
Every `/api/*` response carries `Cache-Control: no-store`.

**Authentication** – cookie session (`JSESSIONID`, HttpOnly, SameSite=Lax), created by logging in.

| Path prefix                  | Requires                               | Otherwise                  |
|------------------------------|----------------------------------------|----------------------------|
| `/api/me/**`, `/api/rides/**`| any logged-in user                     | `401 NIEZALOGOWANY`        |
| `/api/service/**`            | `serwisant` or `administrator`         | `401` anonymous, `403` other roles |
| `/api/admin/**`              | `administrator`                        | `401` anonymous, `403` other roles |
| everything else              | public (individual endpoints may say otherwise) | –                 |

Roles are exposed as `"klient"`, `"serwisant"`, `"administrator"`. A blocked account (`zablokowany`) gets
`403 BRAK_UPRAWNIEN` on every `/api/*` request except `POST /api/auth/logout`; a session whose user no longer exists
gets `401`.

**CSRF** – every request other than `GET`, `HEAD`, `OPTIONS` must send the header `X-Requested-With: XMLHttpRequest`,
otherwise `403 BRAK_UPRAWNIEN`.

**Errors** – proper HTTP status and body:

```json
{ "blad": { "kod": "WALIDACJA", "komunikat": "Nieprawidłowe parametry stronicowania.", "pola": { "liczba": "Wartość musi być liczbą całkowitą od 1 do 100." } } }
```

`pola` is always present (empty object when not field-specific); `komunikat` is user-facing Polish text.

| Status | `kod`                 | Meaning                                   |
|--------|-----------------------|-------------------------------------------|
| 400    | `WALIDACJA`           | malformed JSON, wrong content type, invalid field/parameter |
| 401    | `NIEZALOGOWANY`       | no (valid) session                        |
| 403    | `BRAK_UPRAWNIEN`      | missing CSRF header, wrong role, blocked account |
| 404    | `NIE_ZNALEZIONO`      | resource doesn't exist                    |
| 405    | `METODA_NIEDOZWOLONA` | HTTP method not supported for this URL    |
| 409    | `KONFLIKT`            | state conflict (e.g. scooter already rented) |
| 500    | `BLAD_SERWERA`        | unexpected error (details only in server log) |

**Pagination** – list endpoints accept `?strona=1&liczba=20` (`strona` ≥ 1, default 1; `liczba` 1..100, default 20;
anything else → `400 WALIDACJA` with the offending names in `pola`) and return:

```json
{ "elementy": [ ], "strona": 1, "liczba": 20, "razem": 57 }
```

## Endpoints

### `GET /api/health`

Public liveness probe.

- Auth: none. Params: none.
- `200`:

```json
{ "status": "ok", "wersja": "1.0.0", "schemat": 1 }
```

`schemat` is the highest applied migration from `schema_version` (`1` if the table doesn't exist yet).

```bash
curl http://localhost:8080/scootify/api/health
```

## Auth – `/api/auth/*`

<!-- Filled by #18. Replace this comment with the section; keep other sections untouched. -->

_Not implemented yet._

## Scooter catalog – `/api/scooters`

<!-- Filled by #12, #20. Replace this comment with the section; keep other sections untouched. -->

_Not implemented yet._

## Public content – pricing, zones, stats, contact

<!-- Filled by #13. Replace this comment with the section; keep other sections untouched. -->

_Not implemented yet._

## Rides – `/api/rides/*`

<!-- Filled by #21. Replace this comment with the section; keep other sections untouched. -->

_Not implemented yet._

## My account – `/api/me/*`

<!-- Filled by #22, #23. Replace this comment with the section; keep other sections untouched. -->

_Not implemented yet._

## Fault reports – `/api/reports`

<!-- Filled by #23, #32. Replace this comment with the section; keep other sections untouched. -->

_Not implemented yet._

## Admin – fleet

<!-- Filled by #30. Replace this comment with the section; keep other sections untouched. -->

_Not implemented yet._

## Admin – dashboard & rentals

<!-- Filled by #31. Replace this comment with the section; keep other sections untouched. -->

_Not implemented yet._

## Admin – users

<!-- Filled by #33. Replace this comment with the section; keep other sections untouched. -->

_Not implemented yet._

## Admin – pricing & zones

<!-- Filled by #34. Replace this comment with the section; keep other sections untouched. -->

_Not implemented yet._

## Service – tasks & map

<!-- Filled by #41. Replace this comment with the section; keep other sections untouched. -->

_Not implemented yet._

## Service – on-site actions

<!-- Filled by #42. Replace this comment with the section; keep other sections untouched. -->

_Not implemented yet._

## Service – relocation

<!-- Filled by #43. Replace this comment with the section; keep other sections untouched. -->

_Not implemented yet._
