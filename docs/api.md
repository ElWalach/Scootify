# Scootify REST API

Contract for every `/api/*` endpoint. Conventions below are binding for all endpoints (see also
`docs/architecture.md` §2). Every new or changed endpoint is documented here in the same PR.

## Contents

- [Conventions](#conventions)
- [Endpoints](#endpoints)
  - [`GET /api/health`](#get-apihealth)
- [Auth – `/api/auth/*`](#auth--apiauth)
  - [`POST /api/auth/register`](#post-apiauthregister)
  - [`POST /api/auth/login`](#post-apiauthlogin)
  - [`POST /api/auth/logout`](#post-apiauthlogout)
  - [`GET /api/auth/me`](#get-apiauthme)
  - [`POST /logowanie` – form login](#post-logowanie--form-login-not-json)
- [Scooter catalog – `/api/scooters`](#scooter-catalog--apiscooters)
  - [`GET /api/scooters`](#get-apiscooters)
  - [`GET /api/scooters/{id}`](#get-apiscootersid)
  - [Reserving and renting – client role only](#reserving-and-renting--client-role-only)
  - [`POST /api/scooters/{id}/reserve`](#post-apiscootersidreserve)
  - [`DELETE /api/scooters/{id}/reserve`](#delete-apiscootersidreserve)
  - [`POST /api/scooters/{id}/rent`](#post-apiscootersidrent)
- [Public content – pricing, zones, stats, contact](#public-content--pricing-zones-stats-contact)
  - [`GET /api/pricing`](#get-apipricing)
  - [`GET /api/zones`](#get-apizones)
  - [`GET /api/stats`](#get-apistats)
  - [`POST /api/contact`](#post-apicontact)
- [Rides – `/api/rides/*`](#rides--apirides)
  - [`GET /api/rides/active`](#get-apiridesactive)
  - [`POST /api/rides/{id}/pause` · `POST /api/rides/{id}/resume`](#post-apiridesidpause--post-apiridesidresume)
  - [`POST /api/rides/{id}/end`](#post-apiridesidend)
- [My account – `/api/me/*`](#my-account--apime)
  - [`GET /api/me/rides?okres=&strona=&liczba=`](#get-apimeridesokresstronaliczba)
  - [`GET /api/me/wallet`](#get-apimewallet)
  - [`POST /api/me/wallet/topup`](#post-apimewallettopup)
  - [`POST /api/me/wallet/packages`](#post-apimewalletpackages)
  - [`GET /api/me/transactions?strona=&liczba=`](#get-apimetransactionsstronaliczba)
  - [`GET /api/me`](#get-apime)
  - [`PATCH /api/me`](#patch-apime)
  - [`POST /api/me/password`](#post-apimepassword)
- [Fault reports – `/api/reports`](#fault-reports--apireports)
  - [`POST /api/reports`](#post-apireports)
  - [`POST /api/reports/{id}/photo`](#post-apireportsidphoto)
  - [`GET /api/uploads/{name}`](#get-apiuploadsname)
  - [`GET /api/me/reports`](#get-apimereports)
  - [`GET /api/me/last-scooter`](#get-apimelast-scooter)
  - [`GET /api/reports` – staff listing](#get-apireports--staff-listing)
  - [`GET /api/reports/{id}` – detail](#get-apireportsid--detail)
  - [`PATCH /api/admin/reports/{id}` – assign, priority, status](#patch-apiadminreportsid--assign-priority-status)
  - [`GET /api/admin/service-staff`](#get-apiadminservice-staff)
  - [`GET /api/admin/tasks?status=&typ=&strona=&liczba=` – service tasks](#get-apiadmintasksstatustypstronaliczba--service-tasks)
  - [`POST /api/admin/tasks` – manual service task](#post-apiadmintasks--manual-service-task)
- [Admin – fleet](#admin--fleet)
  - [`GET /api/admin/scooters`](#get-apiadminscooters)
  - [`GET /api/admin/scooters/{id}`](#get-apiadminscootersid)
  - [`POST /api/admin/scooters`](#post-apiadminscooters)
  - [`PUT /api/admin/scooters/{id}`](#put-apiadminscootersid)
  - [`DELETE /api/admin/scooters/{id}`](#delete-apiadminscootersid)
  - [`PATCH /api/admin/scooters/{id}/status`](#patch-apiadminscootersidstatus)
  - [`GET /api/admin/scooters/{id}/history`](#get-apiadminscootersidhistory)
  - [`GET /api/admin/models`, `GET /api/admin/zones`](#get-apiadminmodels-get-apiadminzones)
- [Admin – dashboard & rentals](#admin--dashboard--rentals)
  - [`GET /api/admin/dashboard`](#get-apiadmindashboard)
  - [`GET /api/admin/rentals`](#get-apiadminrentals)
  - [`GET /api/admin/rentals.csv`](#get-apiadminrentalscsv)
- [Admin – users](#admin--users)
  - [`GET /api/admin/users?q=&rola=&zablokowany=&strona=&liczba=`](#get-apiadminusersqrolazablokowanystronaliczba)
  - [`GET /api/admin/users/{id}`](#get-apiadminusersid)
  - [`POST /api/admin/users`](#post-apiadminusers)
  - [`PATCH /api/admin/users/{id}`](#patch-apiadminusersid)
  - [`DELETE /api/admin/users/{id}`](#delete-apiadminusersid)
- [Admin – pricing & zones](#admin--pricing--zones)
  - [Pricing – `/api/admin/pricing`](#pricing--apiadminpricing)
  - [Zones – `/api/admin/zones`](#zones--apiadminzones)
- [Service – tasks & map](#service--tasks--map)
  - [`GET /api/service/tasks?status=&typ=&moje=&lat=&lng=&strona=&liczba=`](#get-apiservicetasksstatustypmojelatlngstronaliczba)
  - [`POST /api/service/tasks/{id}/start`](#post-apiservicetasksidstart)
  - [`POST /api/service/tasks/{id}/complete`](#post-apiservicetasksidcomplete)
  - [`GET /api/service/summary`](#get-apiservicesummary)
  - [`GET /api/service/map`](#get-apiservicemap)
- [Service – on-site actions](#service--on-site-actions)
  - [`GET /api/service/scooters/by-code/{kodQr}`](#get-apiservicescootersby-codekodqr)
  - [`POST /api/service/scooters/{id}/battery-swap`](#post-apiservicescootersidbattery-swap)
  - [`POST /api/service/scooters/{id}/pickup`](#post-apiservicescootersidpickup)
  - [`POST /api/service/scooters/{id}/tests`](#post-apiservicescootersidtests)
  - [`GET /api/service/scooters/{id}/tests?strona=&liczba=`](#get-apiservicescootersidtestsstronaliczba)
  - [`PATCH /api/service/reports/{id}`](#patch-apiservicereportsid)
- [Service – relocation](#service--relocation)
  - [`GET /api/service/relocations/{taskId}`](#get-apiservicerelocationstaskid)
  - [`POST /api/service/relocations/{taskId}/vehicles/{scooterId}/pickup`](#post-apiservicerelocationstaskidvehiclesscooteridpickup)
  - [`POST /api/service/relocations/{taskId}/vehicles/{scooterId}/deliver`](#post-apiservicerelocationstaskidvehiclesscooteriddeliver)
- [Hulajnogi – `/api/hulajnogi`](#hulajnogi-rest-z-instrukcji-etapu-3--apihulajnogi)
- [JWT (course stage 4) – `/api/jwt/*`](#jwt-course-stage-4--apijwt)
  - [`POST /api/jwt/login`](#post-apijwtlogin)
  - [`GET /api/jwt/me`](#get-apijwtme)

## Conventions

**Base URL** – `http://<host>:8080/scootify/api` (Tomcat context `/scootify`, base path `/api`).
In dev the Vite server proxies `/api` to Tomcat.

**Format** – JSON, UTF-8. Request bodies need `Content-Type: application/json` (file uploads: `multipart/form-data`);
otherwise `415 NIEOBSLUGIWANY_TYP`; a body over 1 MiB gets `413 ZA_DUZE_ZADANIE`. Field names and query parameters are Polish camelCase (`kodQr`, `strona`, `liczba`).
Times are ISO strings `yyyy-MM-dd'T'HH:mm:ss` (local time), money is PLN with 2 decimals. `null` values are
serialised explicitly. Success statuses: `200` read/update, `201` + body on create, `204` empty success.
Every `/api/*` response carries `Cache-Control: no-store`.

**Authentication** – cookie session (`JSESSIONID`, HttpOnly, SameSite=Lax), created by logging in. Selected endpoints
also accept a `Bearer` access token, see [JWT](#jwt-course-stage-4--apijwt).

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

**Trying it with curl** – the examples share one cookie jar. Log in once with `curl -c jar -b jar …` (`-c` stores the
`JSESSIONID` the server sends, `-b` sends it back), then pass `-c jar -b jar` to every call that needs the session.
Log in as a dev account from the README: `JanKowalski` (client) for `/api/me/**`, `/api/rides/**` and rentals, `serwis`
for `/api/service/**`, `admin` for `/api/admin/**`. Every non-`GET` example sends `X-Requested-With: XMLHttpRequest` and
`Content-Type: application/json`. Photo and checklist uploads use `-F` (`multipart/form-data`, set by curl itself), so
those examples send no JSON header.

**Errors** – proper HTTP status and body:

```json
{ "blad": { "kod": "WALIDACJA", "komunikat": "Nieprawidłowe parametry stronicowania.", "pola": { "liczba": "Wartość musi być liczbą całkowitą od 1 do 100." } } }
```

`pola` is always present (empty object when not field-specific); `komunikat` is user-facing Polish text.

| Status | `kod`                 | Meaning                                   |
|--------|-----------------------|-------------------------------------------|
| 400    | `WALIDACJA`           | malformed JSON, invalid field/parameter   |
| 401    | `NIEZALOGOWANY`       | no (valid) session or token               |
| 401    | `NIEPRAWIDLOWY_TOKEN` | Bearer token invalid or expired (only where Bearer is accepted: `/api/jwt/me`, `POST`/`PUT` `/api/hulajnogi`) |
| 403    | `BRAK_UPRAWNIEN`      | missing CSRF header, wrong role, blocked account |
| 404    | `NIE_ZNALEZIONO`      | resource doesn't exist                    |
| 405    | `METODA_NIEDOZWOLONA` | HTTP method not supported for this URL    |
| 413    | `ZA_DUZE_ZADANIE`     | request body larger than 1 MiB            |
| 415    | `NIEOBSLUGIWANY_TYP`  | JSON body without `Content-Type: application/json` |
| 409    | `KONFLIKT`            | state conflict (e.g. scooter already rented) |
| 422    | `POZA_STREFA`         | the vehicle is outside its target zone (service relocation) |
| 429    | `ZA_DUZO_ZAPYTAN`     | rate limit exceeded (e.g. contact form)   |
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

Cookie-session endpoints. Every `POST` needs `X-Requested-With: XMLHttpRequest` and `Content-Type: application/json`.
The session attributes (`userId`, `login`, `uprawnienia`) are the stage-1 ones (see `docs/stage1.md`). The password
(hash) is never returned.

**`User`** object:

```json
{ "id": 7, "login": "jan@example.com", "imieNazwisko": "Jan Kowalski", "email": "jan@example.com",
  "telefon": "+48 123 456 789", "rola": "klient", "saldo": 0.0, "zablokowany": false,
  "utworzono": "2026-03-01T12:00:00" }
```

`rola` is `"klient" | "serwisant" | "administrator"`. Stage-1 accounts have `imieNazwisko`, `email`, `telefon`,
`utworzono` = `null`.

### `POST /api/auth/register`

Creates a `klient` (saldo 0, `login` = e-mail) and logs them in (new session, 20 min inactivity).

```json
{ "imieNazwisko": "Jan Kowalski", "email": "jan@example.com", "telefon": "+48 123 456 789",
  "haslo": "correct-horse-battery", "haslo2": "correct-horse-battery",
  "akceptacjaRegulaminu": true, "zgodaMarketing": false }
```

- `201` + `User`, `Set-Cookie: JSESSIONID=…`.
- `400 WALIDACJA` with every bad field in `pola`: `imieNazwisko` 3–80 chars; `email` valid format, ≤ 120 chars;
  `telefon` `^\+?[0-9 ]{9,15}$`; `haslo` 12–128 chars; `haslo2` equal to `haslo`; `akceptacjaRegulaminu` must be `true`.
- `409 KONFLIKT` with `pola.email` – the e-mail (case-insensitive) is already registered.

### `POST /api/auth/login`

```json
{ "login": "jan@example.com", "haslo": "correct-horse-battery", "zapamietaj": false }
```

`login` is the login **or** the e-mail, case-insensitive. The session id is rotated (any previous session is
invalidated). Inactivity timeout is 20 min, or 14 days with `"zapamietaj": true` – in that case the response also
carries a second `Set-Cookie: JSESSIONID=…; Expires=<+14 days>` so the cookie survives a browser restart.

- `200` + `User`.
- `400 WALIDACJA` – `login` or `haslo` missing (`pola`).
- `401 NIEPRAWIDLOWE_DANE` "Nieprawidłowy login lub hasło." – unknown login or wrong password (same answer for both).
- `403 KONTO_ZABLOKOWANE` "Twoje konto jest zablokowane. Skontaktuj się z nami." – correct password, blocked account.
- `429 ZA_DUZO_ZAPYTAN` – 5 failed attempts for the same account within 10 minutes; refused (even with the right
  password) until the oldest failure is 10 minutes old. In-memory, per server instance, reset on restart and after a
  successful login. Counted per account (login and e-mail count together), so it can also lock out the real owner.

### `POST /api/auth/logout`

`204`, no body. Idempotent (also without a session); allowed for blocked accounts.

### `GET /api/auth/me`

`200` + `User` (fresh from the database), or `401 NIEZALOGOWANY` without a valid session.

```bash
curl -i -c jar -b jar -X POST http://localhost:8080/scootify/api/auth/login -H 'X-Requested-With: XMLHttpRequest' \
  -H 'Content-Type: application/json' -d '{"login":"jan@example.com","haslo":"correct-horse-battery"}'
curl -b jar http://localhost:8080/scootify/api/auth/me
```

### `POST /logowanie` – form login (not JSON)

Classic HTML-form login, same checks as `POST /api/auth/login` (validation, throttling, blocked accounts). Body:
`application/x-www-form-urlencoded` with `login` and `haslo`. No `X-Requested-With` header is needed.

- Success: `303 See Other`, `Location: /scootify/app`, and a new `JSESSIONID` cookie (same session as the JSON login).
- Failure (bad credentials, blocked, throttled, missing fields): `303`, `Location: /scootify/logowanie?blad=1`.
- `415` (plain text) – `Content-Type` is not form-urlencoded (e.g. JSON).
- `403` (plain text) – an `Origin` header that is not this server's origin (or, without `Origin`, a `Referer` from
  another site). Requests with neither header are allowed.
- `500 BLAD_SERWERA` – database error.
- `GET /logowanie` forwards to the React login page.

```bash
curl -i -c jar -b jar -X POST http://localhost:8080/scootify/logowanie   -H 'Content-Type: application/x-www-form-urlencoded' --data 'login=jan@example.com&haslo=correct-horse-battery'
```

## Scooter catalog – `/api/scooters`

### `GET /api/scooters`

Public catalog (no login). All parameters are optional and combinable; unknown parameters are ignored.

| Param | Meaning |
|---|---|
| `status` | one or more of `dostepna`, `zarezerwowana`, `w_uzyciu`, `do_naladowania`, `w_serwisie` – repeat the param or use a comma list |
| `bateriaOd`, `bateriaDo` | battery range, integers 0–100 (`bateriaOd` ≤ `bateriaDo`) |
| `strefa` | zone id |
| `model` | model id |
| `q` | case-insensitive **prefix** of `kodQr` (max 50 chars; `%` and `_` are literal) |
| `lat`, `lng`, `promien` | reference point (`lat` −90..90, `lng` −180..180, given together) and optional radius in meters (1..100000). With a point every item gets `odleglosc` (meters, rounded) and `sort=odleglosc` is allowed; with `promien` only scooters within the radius are returned. `promien` without `lat`/`lng` → `400` |
| `minLat`, `maxLat`, `minLng`, `maxLng` | bounding box (map viewport); all four together, min ≤ max |
| `sort` | `id` (default), `bateria`, `-bateria`, `kodQr`, `odleglosc` (needs `lat`+`lng`); ties are broken by `id` |
| `strona`, `liczba` | pagination (see Conventions) |

Item (`Scooter`):

| Field | Notes |
|---|---|
| `id`, `kodQr`, `status`, `bateria`, `szerokosc`, `dlugosc` | |
| `zasiegKm` | remaining range: model range × `bateria`/100, rounded to 1 decimal |
| `model` | `{ id, producent, nazwa, maxPredkosc }` |
| `strefa` | `{ id, nazwa, typ }` (`typ`: `parkowanie` \| `popyt` \| `obszar`) |
| `odleglosc` | meters from `lat`/`lng`; `null` when no reference point was given |

**Privacy** – anonymous callers and clients never see a `zarezerwowana` scooter reserved by someone else (it is
absent from lists, `razem` does not count it and `GET /api/scooters/{id}` answers `404`); a client does see their own
reservation. `serwisant` and `administrator` see everything. A reservation whose `zarezerwowanaDo` is in the past
counts as **expired = free**: the scooter is reported as `dostepna`, is visible to everyone, matches `status=dostepna`
and can be reserved or rented by anyone.

- `200`:

```json
{
  "elementy": [
    {
      "id": 1, "kodQr": "SC-001", "status": "dostepna", "bateria": 90,
      "szerokosc": 52.2297, "dlugosc": 21.0122, "zasiegKm": 27.0,
      "model": { "id": 1, "producent": "Xiaomi", "nazwa": "Mi 4", "maxPredkosc": 25 },
      "strefa": { "id": 1, "nazwa": "Centrum", "typ": "parkowanie" },
      "odleglosc": null
    }
  ],
  "strona": 1, "liczba": 20, "razem": 6
}
```

- `400 WALIDACJA` – invalid status / battery / id / coordinates / sort / paging; offending parameters are listed in
  `pola`, e.g. `{ "blad": { "kod": "WALIDACJA", "komunikat": "Nieprawidłowe parametry zapytania.", "pola": { "status": "Nieznany status „zepsuta”. …" } } }`.

```bash
# everything, first page
curl 'http://localhost:8080/scootify/api/scooters'
# scooters in service, 10 per page
curl 'http://localhost:8080/scootify/api/scooters?status=w_serwisie&strona=1&liczba=10'
# available or needing a charge, battery ≥ 30 %, strongest battery first
curl 'http://localhost:8080/scootify/api/scooters?status=dostepna,do_naladowania&bateriaOd=30&sort=-bateria'
# QR code prefix
curl 'http://localhost:8080/scootify/api/scooters?q=sc-00'
# within 500 m of a point, nearest first (adds "odleglosc")
curl 'http://localhost:8080/scootify/api/scooters?lat=52.2297&lng=21.0122&promien=500&sort=odleglosc'
# map viewport
curl 'http://localhost:8080/scootify/api/scooters?minLat=52.22&maxLat=52.24&minLng=21.0&maxLng=21.03'
```

### `GET /api/scooters/{id}`

Public. Returns the same `Scooter` (without `odleglosc`) plus `numerSeryjny` (string or null), `dataZakupu`
(`yyyy-MM-dd` or null) and `online` (boolean).

- `200` – scooter object.
- `404 NIE_ZNALEZIONO` – unknown id, non-numeric id, or a scooter hidden by the privacy rule above.

```bash
curl http://localhost:8080/scootify/api/scooters/1
```

### Reserving and renting – client role only

`POST|DELETE /api/scooters/{id}/reserve` and `POST /api/scooters/{id}/rent` need a logged-in **klient**
(`401 NIEZALOGOWANY` anonymous, `403 BRAK_UPRAWNIEN` serwisant/administrator). No request body. Unknown or
non-numeric `{id}` → `404 NIE_ZNALEZIONO`. Every precondition failure is `409` with a specific `kod` and a Polish
`komunikat`:

| `kod` | When |
|---|---|
| `NIEDOSTEPNA` | scooter is not `dostepna` (or an expired reservation) and not reserved by the caller – also when another client wins a race |
| `AKTYWNA_REZERWACJA` | the caller already holds a non-expired reservation (`reserve` only) |
| `AKTYWNY_PRZEJAZD` | the caller already has an `aktywny`/`wstrzymany` ride (`rent` only) |
| `BRAK_SRODKOW` | `saldo` is below the unlock fee and the caller has no active package (`rent` only); the message names the amount, e.g. „Wymagane: 5,00 zł.” |
| `KONTO_ZABLOKOWANE` | blocked account (`rent`). In practice `ApiSecurityFilter` already answers `403` to blocked sessions, so this `409` is a service-level safety net |

Reserve and rent are each a single transaction; the scooter is claimed with a conditional `UPDATE … WHERE status = …`
and its row count, so of two simultaneous requests for one scooter exactly one succeeds and the other gets
`409 NIEDOSTEPNA`. Every scooter status change is appended to `historia_statusow` (`encja = 'hulajnoga'`).

### `POST /api/scooters/{id}/reserve`

Holds a scooter for **10 minutes** (`zarezerwowana`, `zarezerwowana_przez`, `zarezerwowana_do`). Allowed when the
scooter is `dostepna` or its previous reservation has expired. One active reservation per user.

- `200` – `{ "hulajnoga": Scooter, "zarezerwowanaDo": "2026-05-01T12:10:00" }` (`Scooter` as in the catalog,
  `status: "zarezerwowana"`).
- `409 NIEDOSTEPNA` / `409 AKTYWNA_REZERWACJA` – see the table above.

```bash
curl -c jar -b jar -X POST -H 'X-Requested-With: XMLHttpRequest' -H 'Content-Type: application/json' \
  http://localhost:8080/scootify/api/scooters/1/reserve
```

### `DELETE /api/scooters/{id}/reserve`

Releases the caller's own reservation (scooter becomes `dostepna`).

- `204` – released.
- `404 NIE_ZNALEZIONO` – the scooter does not exist, is not reserved, or is reserved by someone else.

### `POST /api/scooters/{id}/rent`

Starts a ride. The scooter must be `dostepna`, reserved by the caller, or have an expired reservation. The unlock fee
is `oplata_odblokowanie` of the active `minutowy` price-list entry (0 if none); a package counts as active when
`wazny_do` is in the future and `pozostale_minuty` is `NULL` or > 0. The fee itself is settled when the ride ends
(not at rent time). Effects (one transaction): scooter → `w_uzyciu` (reservation cleared), new `przejazdy` row
(`aktywny`, start = scooter position, `rozpoczecie` = now), history row.

- `201` – `Ride`:

```json
{
  "id": 7,
  "hulajnoga": { "id": 1, "kodQr": "SC-001", "status": "w_uzyciu", "bateria": 90, "szerokosc": 52.2297,
                 "dlugosc": 21.0122, "zasiegKm": 27.0,
                 "model": { "id": 1, "producent": "Xiaomi", "nazwa": "Mi 4", "maxPredkosc": 25 },
                 "strefa": { "id": 1, "nazwa": "Centrum", "typ": "parkowanie" }, "odleglosc": null },
  "status": "aktywny",
  "rozpoczecie": "2026-05-01T12:00:00", "zakonczenie": null,
  "czasSek": 0, "dystansKm": 0.0, "koszt": 0.0, "kosztBiezacy": null, "oplataDodatkowa": 0.0,
  "start": { "szerokosc": 52.2297, "dlugosc": 21.0122 },
  "koniec": null
}
```

  `czasSek` is the elapsed time (up to now while the ride is running); `koniec` is `{ szerokosc, dlugosc }` once the
  ride has ended.
- `409` – `AKTYWNY_PRZEJAZD`, `NIEDOSTEPNA`, `BRAK_SRODKOW` (see above):
  `{ "blad": { "kod": "BRAK_SRODKOW", "komunikat": "Niewystarczające środki na koncie. Wymagane: 5,00 zł.", "pola": {} } }`

```bash
curl -c jar -b jar -X POST -H 'X-Requested-With: XMLHttpRequest' -H 'Content-Type: application/json' \
  http://localhost:8080/scootify/api/scooters/1/rent
```

## Public content – pricing, zones, stats, contact

All four endpoints are public (no login). Only `POST /api/contact` needs the CSRF header.

### `GET /api/pricing`

Active price-list entries (`aktywny = 1`) ordered by `kolejnosc`. Params: none.

- `200` – array of:

```json
[
  { "id": 1, "nazwa": "Minutowy", "typ": "minutowy", "cena": 0.5, "oplataOdblokowanie": 3.0,
    "minuty": null, "waznoscDni": null, "opis": "Płacisz tylko za przejechane minuty.",
    "cechy": ["Bez zobowiązań", "Rozliczenie co minutę"], "wyrozniony": false },
  { "id": 2, "nazwa": "Pakiet 60", "typ": "pakiet", "cena": 25.0, "oplataOdblokowanie": 0.0,
    "minuty": 60, "waznoscDni": 30, "opis": null, "cechy": [], "wyrozniony": true }
]
```

`typ` is `"minutowy" | "pakiet" | "abonament"`. `cechy` is always an array (empty when none). `minuty` and
`waznoscDni` are `null` when not applicable.

### `GET /api/zones`

Zones with polygons for the map.

- Query: `typ` (optional) – `parkowanie` | `popyt` | `obszar`; any other value → `400 WALIDACJA` (`pola.typ`).
- `200` – array ordered by `id`:

```json
[ { "id": 1, "nazwa": "Rynek", "typ": "parkowanie",
    "wielokat": [[51.11, 17.03], [51.12, 17.04], [51.11, 17.05]], "liczbaHulajnog": 12 } ]
```

`wielokat` is a list of `[lat, lng]` pairs (empty array if the zone has no polygon). `liczbaHulajnog` counts all
scooters assigned to the zone, whatever their status.

### `GET /api/stats`

Numbers for the home hero. Params: none.

- `200`:

```json
{ "pojazdy": 120, "dostepne": 87, "ocena": 4.8 }
```

`pojazdy` – all scooters, `dostepne` – those with status `dostepna`, `ocena` – constant `4.8`.

### `POST /api/contact`

Stores a message from the contact form.

- Headers: `Content-Type: application/json`, `X-Requested-With: XMLHttpRequest`.
- Body:

```json
{ "imie": "Anna", "email": "anna@example.com", "wiadomosc": "Czy mogę zwrócić hulajnogę poza strefą?" }
```

- Validation (values are trimmed): `imie` 1–80 characters, `email` valid address ≤ 120 characters, `wiadomosc`
  10–2000 characters.
- `201` – `{ "id": 17 }`
- `400 WALIDACJA` – all invalid fields are listed in `pola` (`imie`, `email`, `wiadomosc`).
- `403 BRAK_UPRAWNIEN` – missing CSRF header.
- `429 ZA_DUZO_ZAPYTAN` – more than 5 valid messages within an hour from one session (sliding window kept in the
  `HttpSession`; invalid submissions don't count, a new session starts a new quota).

```bash
curl -i -c jar -b jar -X POST http://localhost:8080/scootify/api/contact \
  -H 'Content-Type: application/json' -H 'X-Requested-With: XMLHttpRequest' \
  -d '{"imie":"Anna","email":"anna@example.com","wiadomosc":"Dzień dobry, mam pytanie."}'
```

## Rides – `/api/rides/*`

The caller's own ride. Any logged-in user passes `ApiSecurityFilter`; pause/resume/end additionally require that the
ride belongs to the caller (`403 BRAK_UPRAWNIEN` for someone else's ride, `404` for an unknown id). A ride is started
with `POST /api/scooters/{id}/rent` (see above). Every non-GET call needs the `X-Requested-With` header.

`Ride` is the object returned by `rent` (see above), with these differences for a running ride read through this
section: `kosztBiezacy` is the price **if the ride ended now** (unlock fee + minutes, after the package/subscription,
without the out-of-zone fee; `null` in the `rent` response and for finished rides), `dystansKm` and
`hulajnoga.bateria` are simulated from the elapsed time (the stored battery only changes when the ride ends), `koszt`
is `0` until the ride ends. For a finished ride `koszt` is the price of the ride itself, `oplataDodatkowa` the
out-of-zone fee (not part of `koszt`).

### `GET /api/rides/active`

- `200` – the caller's `aktywny` or `wstrzymany` `Ride` with live `czasSek`, `kosztBiezacy`, `dystansKm`, `hulajnoga.bateria`.
- `204` – no running ride (empty body).

```bash
curl -b jar http://localhost:8080/scootify/api/rides/active
```

### `POST /api/rides/{id}/pause` · `POST /api/rides/{id}/resume`

No body. `aktywny` → `wstrzymany` and back; the scooter stays `w_uzyciu`. **A paused ride is billed exactly like a
running one** (same time, same rate – there is no pause discount); it only tells the app/fleet that the scooter is
parked for a moment.

- `200` – the updated `Ride` (live values as above).
- `403` – not the caller's ride · `404` – unknown id.
- `409 KONFLIKT` – already paused / not paused, or the ride is finished.

### `POST /api/rides/{id}/end`

Ends the ride and settles it in **one transaction**. Body is optional: `{ "szerokosc": 52.23, "dlugosc": 21.01 }`
is the position where the scooter was left; send both or neither (`400 WALIDACJA` otherwise, or for values outside
−90…90 / −180…180). Without a body the end point is simulated: a random point at most `dystansKm` from the start,
inside an `obszar` zone (if any are defined).

- `200` – `RideSummary`:

```json
{
  "przejazd": { "id": 7, "status": "zakonczony", "koszt": 9.0, "oplataDodatkowa": 0.0, "czasSek": 450, "dystansKm": 2.0,
                "koniec": { "szerokosc": 52.25, "dlugosc": 21.0 }, "hulajnoga": { "id": 1, "status": "dostepna", "bateria": 76 } },
  "rozliczenie": { "odblokowanie": 5.0, "minuty": 8, "stawka": 0.5, "zPakietu": 0, "rabat": 0.0,
                   "oplataDodatkowa": 0.0, "razem": 9.0 },
  "saldoPo": 91.0,
  "pozaStrefa": false
}
```

  (`przejazd` is the full `Ride`, abbreviated here.) `rozliczenie.razem = odblokowanie + (minuty − zPakietu) × stawka
  − rabat + oplataDodatkowa`; `zPakietu` counts the minutes that cost nothing because of a package or the
  subscription's daily allowance; `pozaStrefa` is `true` when `oplataDodatkowa` was charged.
- `403` – not the caller's ride · `404` – unknown id · `409 KONFLIKT` – the ride is already finished.

**Pricing rules** (`PricingCalculator`, all amounts PLN, `HALF_UP` to 2 dp)

| Rule | Detail |
|------|--------|
| Minutes | `ceil(seconds / 60)`, at least 1 |
| Minute plan | `oplata_odblokowanie + minuty × cena` of the active `minutowy` price-list entry (0 when none) |
| Package (`pakiet`, not expired, minutes left) | unlock fee waived; minutes are taken from the package(s) first (soonest expiry first), the rest is billed at the minute rate; `pakiety_uzytkownika.pozostale_minuty` is decremented, `przejazdy.pakiet_id` points at the first package used. `pozostale_minuty = NULL` = unlimited |
| Subscription (`abonament`, not expired) | unlock fee waived; 30 free minutes per calendar day (used up first; minutes of the user's rides that ended earlier today, after the purchase, count against them), 10 % off the remaining paid minutes |
| Both | subscription allowance → package minutes → paid minutes (with the 10 % off) |
| Out of zone | the end point is not inside any `parkowanie` polygon → `oplataDodatkowa = 20.00` (never discounted) and a separate `kara` transaction |

**Simulation** (no telemetry): distance = `minuty × 0.25` km (≈15 km/h); battery −1 % per 2 started minutes (at least
1 %, floor 0).

**Effects of `end`** (one transaction, rolled back on any error): `przejazdy` row → `zakonczony` with
`zakonczenie`, `dystans_km`, `koszt`, `oplata_dodatkowa`, end coordinates; `transakcje`: `przejazd` (negative, the
ride price, always written – `0` when a package covered everything) and `kara` (−20, only out of zone), both linked by
`przejazd_id`; `uzytkownicy.saldo` debited by `razem`; package minutes decremented; scooter → `dostepna`, or
`do_naladowania` when the battery drops below 20 %, with the new battery and coordinates (and `strefa_id` of the
parking zone it was left in), a `historia_statusow` row, and – below 20 % – an automatic `zadania_serwisowe` task
`bateria` (priority `sredni`, `wysoki` below 10 %) unless the scooter already has an open (`otwarte`/`w_toku`) one.
If the balance would end below **−50 zł** the ride still ends and is booked, but its status is `nieoplacony`.

```bash
curl -c jar -b jar -X POST -H 'X-Requested-With: XMLHttpRequest' -H 'Content-Type: application/json' \
  -d '{"szerokosc":52.25,"dlugosc":21.0}' http://localhost:8080/scootify/api/rides/7/end
```

## My account – `/api/me/*`

Every endpoint needs a logged-in user (`401 NIEZALOGOWANY` otherwise) and acts on that user only. Non-`GET` requests
need `X-Requested-With: XMLHttpRequest` and `Content-Type: application/json`. Money is PLN, rounded HALF_UP to 2 decimals.
`/api/me/reports` and `/api/me/last-scooter` are separate endpoints (see "Fault reports").

### `GET /api/me/rides?okres=&strona=&liczba=`

Ride history, newest first. Only finished rides count: `status` `zakonczony` or `nieoplacony` (active and cancelled
rides are not listed). `okres` filters on the ride's start in Europe/Warsaw time: `ten_miesiac` (default),
`poprzedni_miesiac` (previous calendar month) or `wszystkie`; anything else → `400 WALIDACJA` (`pola.okres`).
Paging as in Conventions. `podsumowanie` covers the **whole** period, not just the returned page; `kwota` = sum of
`koszt` + `oplataDodatkowa`.

```json
{ "elementy": [ { "id": 41, "rozpoczecie": "2026-11-12T09:05:00", "zakonczenie": "2026-11-12T09:14:00",
    "czasSek": 540, "dystansKm": 1.8, "koszt": 8.3, "oplataDodatkowa": 0.0, "status": "zakonczony",
    "hulajnoga": { "id": 3, "kodQr": "SC-0003" }, "skad": "Podgórze", "dokad": "Poza strefą" } ],
  "strona": 1, "liczba": 20, "razem": 23,
  "podsumowanie": { "liczba": 23, "km": 58.4, "kwota": 142.0 } }
```

`skad` / `dokad` name the `parkowanie` zone whose polygon contains the start / end point (if several overlap, the one
whose centroid is nearest); `"Poza strefą"` when none does, `null` when the ride has no coordinates (stage-1 data).
`czasSek` is `null` without an end time.

### `GET /api/me/wallet`

```json
{ "saldo": 48.2,
  "aktywnyPakiet": { "nazwa": "Pakiet 60 min", "pozostaleMinuty": 42, "waznyDo": "2026-12-20T10:00:00" },
  "metodaPlatnosci": { "typ": "karta", "ostatnie4": "4242" } }
```

`aktywnyPakiet` is the newest purchased package that has not expired and still has minutes, else `null`;
`pozostaleMinuty` / `waznyDo` are `null` for unlimited subscriptions / packages that never expire.
`metodaPlatnosci` is a fictional card – there is no payment gateway.

### `POST /api/me/wallet/topup`

`{ "kwota": 50 }` – any amount from 5 to 500 PLN with at most 2 decimals (the UI offers 20/50/100 and a custom value).
Simulated: the balance is credited immediately and a `doladowanie` transaction is written.

- `200` `{ "saldo": 98.2 }`
- `400 WALIDACJA` – missing / non-numeric / out-of-range / more than 2 decimals (`pola.kwota`).

### `POST /api/me/wallet/packages`

`{ "cennikId": 2 }` – buys an active price-list entry of type `pakiet` or `abonament` from the balance. Creates a
`pakiety_uzytkownika` row (`pozostale_minuty` = the plan's minutes, valid for its `waznosc_dni`) and a `pakiet`
transaction with a negative amount, all in one DB transaction.

- `201` `{ "saldo": 18.21, "aktywnyPakiet": { "nazwa": "…", "pozostaleMinuty": 60, "waznyDo": "…" } }`
- `400 WALIDACJA` – `cennikId` missing, or the entry is a `minutowy` plan (`pola.cennikId`).
- `404 NIE_ZNALEZIONO` – no such (active) price-list entry.
- `409 BRAK_SRODKOW` – balance lower than the price; nothing is changed.

### `GET /api/me/transactions?strona=&liczba=`

Wallet ledger, newest first, paged. `typ` is `doladowanie | przejazd | pakiet | kara`; `kwota` is positive for money in,
negative for money out.

```json
{ "elementy": [ { "id": 9, "typ": "pakiet", "kwota": -29.99, "opis": "Pakiet 60 min", "utworzono": "2026-11-08T18:30:00" } ],
  "strona": 1, "liczba": 20, "razem": 12 }
```

### `GET /api/me`

The logged-in user's profile, same shape as the `PATCH /api/me` answer: the `User` object (see Auth) plus
`"powiadomienia": true|false`. Use it to show the saved notification switch after a page load.

- `200` – the profile object.
- `401 NIEZALOGOWANY` – no valid session.

### `PATCH /api/me`

Partial profile update; send any of `imieNazwisko`, `email`, `telefon`, `powiadomienia` (boolean, e-mail/push
notifications). Fields are validated exactly like registration; the e-mail is trimmed and lower-cased. `login` never
changes (the old login keeps working next to the new e-mail).

- `200` – the `User` object (see Auth) plus `"powiadomienia": true|false`.
- `400 WALIDACJA` – invalid fields in `pola`, or none of the fields sent.
- `409 KONFLIKT` with `pola.email` – the e-mail belongs to another account.

### `POST /api/me/password`

`{ "obecne": "…", "nowe": "…", "nowe2": "…" }`

- `204` – password changed; the session id is rotated (new `Set-Cookie: JSESSIONID`), the session stays logged in.
- `400 WALIDACJA` – `obecne` wrong or missing, `nowe` shorter than 12 / longer than 128 chars or equal to `obecne`,
  `nowe2` different from `nowe` (`pola`).
- `429 ZA_DUZO_ZAPYTAN` – 5 wrong current passwords within 10 minutes.

## Fault reports – `/api/reports`

All endpoints need a logged-in user (`401 NIEZALOGOWANY` otherwise).

`Report` object (returned by every endpoint here):

| Field | Notes |
|---|---|
| `id` | |
| `hulajnoga` | `{ id, kodQr }` |
| `kategoria` | `bateria` \| `hamulec` \| `opona` \| `oswietlenie` \| `kod_qr` \| `inne` |
| `opis` | string or `null` |
| `niezdatna` | the reporter says the scooter can't be ridden |
| `priorytet` | `niski` \| `sredni` \| `wysoki` \| `pilne` (computed, see below) |
| `status` | `nowe` \| `przypisane` \| `w_naprawie` \| `rozwiazane` (new reports are `nowe`) |
| `zdjecie` | stored file name or `null`; the image is served at `/api/uploads/{zdjecie}` |
| `utworzono` | ISO time |

### `POST /api/reports`

Body (JSON): `{ "hulajnogaId"?: 1, "kodQr"?: "SC-001", "kategoria": "hamulec", "opis"?: "…", "niezdatna"?: false }`

- Identify the scooter by `hulajnogaId` or `kodQr` (at least one; if both are sent they must point to the same scooter).
- `kategoria` – one of the values above. `opis` – 0–1000 characters (trimmed), required (non-blank) for `inne`.
  `niezdatna` defaults to `false`.
- **Priority** – `hamulec` → `pilne`; `opona`, `oswietlenie` → `wysoki`; `bateria` → `sredni`; `kod_qr`, `inne` →
  `niski`. `niezdatna: true` raises anything below `wysoki` to `wysoki`.
- **Service task** – every new report, `niezdatna` or not, gets a `naprawa` task (`otwarte`, same priority, unassigned)
  when the automatic rules run right after creation (`TaskGenerator`, see *Service – tasks & map*).
- **Side-effects of `niezdatna: true`** (one transaction): the scooter becomes `w_serwisie` (its reservation, if any,
  is cleared) and a `historia_statusow` row is written – unless it is `w_uzyciu` (the ride is not interrupted) or
  already `w_serwisie`; in every case a service task `naprawa` (`otwarte`, same priority) is created for the report.
- `201` – `Report`, with `Location: …/api/reports/{id}`.
- `400 WALIDACJA` – bad JSON/type, unknown `kategoria`, missing/too long `opis`, no scooter identifier, mismatching
  `hulajnogaId`/`kodQr` (`pola` names the field).
- `404 NIE_ZNALEZIONO` – unknown scooter id / QR code.

```bash
curl -c jar -b jar -X POST http://localhost:8080/scootify/api/reports \
  -H 'X-Requested-With: XMLHttpRequest' -H 'Content-Type: application/json' \
  -d '{"kodQr":"SC-0001","kategoria":"opona","opis":"Przebita dętka","niezdatna":true}'
```

```json
{ "id": 7, "hulajnoga": { "id": 1, "kodQr": "SC-0001" }, "kategoria": "opona", "opis": "Przebita dętka",
  "niezdatna": true, "priorytet": "wysoki", "status": "nowe", "zdjecie": null, "utworzono": "2026-05-04T12:30:00" }
```

### `POST /api/reports/{id}/photo`

Attaches (or replaces) the photo. Only the report's author, `serwisant` or `administrator`.
Body: `multipart/form-data` with the file in the field `zdjecie` (JPEG or PNG, ≤ 5 MB). The declared part content type
**and** the file's magic bytes must both say JPEG/PNG. The client's file name is ignored: the file is stored under
`<directory of the DB file>/uploads/<random UUID>.jpg|png`.

- `200` – updated `Report` (`zdjecie` set; a previous photo file is deleted).
- `400 WALIDACJA` – not multipart, missing/empty `zdjecie`, wrong type, not a real JPEG/PNG, larger than 5 MB.
- `403 BRAK_UPRAWNIEN` – not the author and not staff. `404 NIE_ZNALEZIONO` – unknown report.

```bash
curl -c jar -b jar -X POST http://localhost:8080/scootify/api/reports/7/photo \
  -H 'X-Requested-With: XMLHttpRequest' -F 'zdjecie=@usterka.jpg;type=image/jpeg'
```

### `GET /api/uploads/{name}`

Serves an uploaded photo with `Content-Type: image/jpeg` or `image/png`. `{name}` must match
`[a-f0-9-]+\.(jpg|png)`, otherwise `404`. Allowed for the author of a report that references the file, and for
`serwisant`/`administrator`; other users get `403 BRAK_UPRAWNIEN`; a missing file is `404 NIE_ZNALEZIONO`.

### `GET /api/me/reports`

The caller's own reports, newest first, with their current `status`. Paginated (`strona`, `liczba`).

- `200` – `{ "elementy": [ Report, … ], "strona": 1, "liczba": 20, "razem": 3 }`

### `GET /api/me/last-scooter`

The scooter of the caller's most recent ride (cancelled rides are ignored) – a default for the report form.

- `200` – `{ "id": 6, "kodQr": "SC-006" }`
- `204` – the user has not ridden yet.

### `GET /api/reports` – staff listing

Administrator and `serwisant` only (`401` anonymous, `403 BRAK_UPRAWNIEN` for `klient`).

Query (all optional, a blank value counts as absent):

| param | meaning |
|---|---|
| `status` | `nowe` \| `przypisane` \| `w_naprawie` \| `rozwiazane` (exactly these spellings) |
| `priorytet` | `niski` \| `sredni` \| `wysoki` \| `pilne` |
| `hulajnoga` | scooter id (positive integer) |
| `przypisany` | assignee's user id (positive integer) |
| `strona`, `liczba` | standard pagination; newest report first |

- `200` – `Page<AdminReport>`. Each item has the `Report` fields, with names instead of ids:
  `zglaszajacy: { id, imieNazwisko }`, `przypisany: { id, imieNazwisko } | null`, and `zdjecie` as the URL
  `/api/uploads/{name}` (or `null`).
- `400 WALIDACJA` – an invalid filter value (`pola` names `status`, `priorytet`, `hulajnoga` or `przypisany`).

```json
{ "elementy": [ { "id": 7, "hulajnoga": { "id": 1, "kodQr": "SC-0001" }, "kategoria": "opona", "opis": "Przebita dętka",
                  "niezdatna": true, "priorytet": "wysoki", "status": "przypisane",
                  "zglaszajacy": { "id": 9, "imieNazwisko": "Anna Nowak" },
                  "przypisany": { "id": 14, "imieNazwisko": "Piotr Serwis" }, "zdjecie": null,
                  "utworzono": "2026-05-04T12:30:00" } ],
  "strona": 1, "liczba": 20, "razem": 1 }
```

### `GET /api/reports/{id}` – detail

Same roles as the listing. `200` – the `AdminReport` fields plus `historia`: the status history of the report, oldest
first, each entry `{ id, zStatusu, naStatus, zmienil: { id, login } | null, notatka, zmieniono }`. Priority changes
write no history entry; only status changes do. `404 NIE_ZNALEZIONO` for an unknown or non-numeric id.

### `PATCH /api/admin/reports/{id}` – assign, priority, status

Administrator only (`403` for `serwisant`, `401` anonymous). Body: any of
`{ "przypisanyId": 14, "priorytet": "pilne", "status": "w_naprawie", "notatka": "Wymiana dętki" }`; at least one
field. Absent means "no change"; an explicit `null` for `przypisanyId`, `priorytet` or `status` is `400`.
`notatka` (≤ 500 characters, blank = none) is stored in the history entry of a status change and is refused (`400`)
when the request does not change the status.

**Status machine**: `nowe → przypisane → w_naprawie → rozwiazane`, plus `rozwiazane → przypisane` (reopen).
Anything else is `409 KONFLIKT`. Setting the current status is `409`. `przypisane` and `w_naprawie` need an assignee
(`409` otherwise). Assigning a `rozwiazane` report is `409`.

**Order of processing** (one transaction; any failure rolls everything back):

1. Values are checked: `priorytet` and `status` in their lists, `przypisanyId` a positive integer, `notatka` length → `400`.
2. The report must exist → `404`.
3. The new assignee must be an existing, unblocked `serwisant` → `400` with `pola.przypisanyId` (administrators,
   clients, blocked users and unknown ids are refused). Assigning a resolved report → `409`.
4. The target status: `status` if sent; otherwise `przypisane` when an assignee is sent on a `nowe` report (assigning
   moves `nowe → przypisane`); otherwise unchanged. Transition and assignee rules are checked here.
5. Assignee written; open `naprawa` tasks of the report follow it.
6. Status written, with one `historia_statusow` row (`encja = zgloszenie`). When it becomes `rozwiazane`, the
   `naprawa` task is closed (`wykonane`) and the scooter is released if it is `w_serwisie` and has no other unresolved
   report: `do_naladowania` when its battery is below 20 %, otherwise `dostepna` (one `historia_statusow` row for the
   scooter, note "Zgłoszenie #N rozwiązane"). Scooters in another state (e.g. `w_uzyciu`) are left alone.
7. Priority written.

Reopening (`rozwiazane → przypisane`) does not recreate or reopen the closed `naprawa` task, and does not move the
scooter back to service. Each task closed on resolve gets one `historia_statusow` row (`encja = zadanie`, from its
previous status `otwarte` or `w_toku` to `wykonane`, by the administrator).

Returns `200` with the detail (`GET /api/reports/{id}` shape).

```bash
curl -c jar -b jar -X PATCH http://localhost:8080/scootify/api/admin/reports/7 \
  -H 'X-Requested-With: XMLHttpRequest' -H 'Content-Type: application/json' \
  -d '{"przypisanyId":14,"status":"przypisane","notatka":"Pilne"}'
```

### `GET /api/admin/service-staff`

Administrator only. Active `serwisant` accounts (blocked accounts excluded) for the assignment dropdown. Paged like
every list.

- `200` – `{ "elementy": [ { "id": 14, "imieNazwisko": "Piotr Serwis", "otwarteZadania": 2, "otwarteZgloszenia": 1 } ], "strona": 1, "liczba": 20, "razem": 1 }`.
  `otwarteZadania` counts tasks in `otwarte` or `w_toku`; `otwarteZgloszenia` counts reports in `przypisane` or `w_naprawie`.

### `GET /api/admin/tasks?status=&typ=&strona=&liczba=` – service tasks

Administrator only. Paged, newest first. `status`: `otwarte` \| `w_toku` \| `wykonane` \| `anulowane`;
`typ`: `bateria` \| `naprawa` \| `relokacja` \| `poza_strefa` \| `przeglad`. Invalid values → `400` (`pola`).

- `200` – `Page<AdminTask>`, each item:
  `{ id, typ, status, priorytet, notatka, utworzono, wykonano, zgloszenieId, hulajnoga: {id, kodQr} | null,
  strefaDocelowa: {id, nazwa} | null, przypisany: {id, imieNazwisko} | null, hulajnogi: [ {hulajnoga: {id, kodQr}, status} ] }`.
  `hulajnogi` lists the vehicles of a relocation (`status`: `do_pobrania`, `w_vanie`, `dostarczona`) and is empty for
  other types. `naprawa` tasks are created by reports (#23) and follow the report's assignee.

### `POST /api/admin/tasks` – manual service task

Administrator only. Body:

```json
{ "typ": "relokacja", "strefaDocelowaId": 2, "hulajnogaIds": [3, 4], "priorytet": "wysoki", "notatka": "Do parkingu", "przypisanyId": 14 }
```

| field | rule |
|---|---|
| `typ` | required: `bateria`, `relokacja`, `poza_strefa` or `przeglad`. `naprawa` is refused: repair tasks come from reports |
| `priorytet` | required: `niski` \| `sredni` \| `wysoki` \| `pilne` |
| `hulajnogaId` | not `relokacja`: required, must exist. For `relokacja`: must be absent |
| `hulajnogaIds` | `relokacja` only: required, 1–50 distinct existing scooter ids |
| `strefaDocelowaId` | `relokacja` only: required, must exist |
| `przypisanyId` | optional; an active `serwisant` (`400` on `pola.przypisanyId` otherwise) |
| `notatka` | optional, ≤ 500 characters |

Integers must be JSON numbers (strings and fractions are `400`). A relocation writes the `zadania_serwisowe` row and one
`relokacje_pojazdy` row per scooter (`status: do_pobrania`) in one transaction: an unknown scooter id in the list rolls
back the whole task.

- `201` – the created `AdminTask` (shape above).
- `400 WALIDACJA` – invalid or missing fields, unknown scooter, zone or assignee (`pola` names the field).
- `401` / `403` – anonymous / not an administrator.

## Admin – fleet

All endpoints require the `administrator` role (`401` anonymous, `403` other roles). Non-GET calls need the CSRF
header and `Content-Type: application/json`.

### `GET /api/admin/scooters`

The catalog for the admin panel: **all** statuses (reservations of any user included, an expired reservation is shown
as `dostepna`), with extra columns. Accepts every filter of [`GET /api/scooters`](#get-apiscooters) (`status`,
`bateriaOd`, `bateriaDo`, `strefa`, `model`, `lat`/`lng`/`promien`, bounding box, `sort`, `strona`, `liczba`) with one
difference: **`q`** is a case-insensitive *substring* of `kodQr` **or** `numerSeryjny` (max 50 chars, `%`/`_` literal).

Item = catalog `Scooter` + `numerSeryjny`, `dataZakupu` (`yyyy-MM-dd`), `online`, `ostatniPrzejazd` (start of the
latest non-cancelled ride, ISO time, or `null`), `otwarteZgloszenia` (fault reports not yet `rozwiazane`).

```json
{ "elementy": [ { "id": 7, "kodQr": "SC-0007", "status": "w_serwisie", "bateria": 12,
    "szerokosc": 52.2297, "dlugosc": 21.0122, "zasiegKm": 3.6,
    "model": { "id": 1, "producent": "Xiaomi", "nazwa": "Mi 4", "maxPredkosc": 25 },
    "strefa": { "id": 1, "nazwa": "Centrum", "typ": "parkowanie" },
    "numerSeryjny": "XM-2024-0007", "dataZakupu": "2024-05-01", "online": true,
    "ostatniPrzejazd": "2025-03-04T10:00:00", "otwarteZgloszenia": 1, "odleglosc": null } ],
  "strona": 1, "liczba": 20, "razem": 1 }
```

- `400 WALIDACJA` – invalid filter (`pola` lists the parameters).

### `GET /api/admin/scooters/{id}`

One scooter in the shape above. `404` for an unknown id.

### `POST /api/admin/scooters`

Request:

```json
{ "kodQr": "SC-0042", "modelId": 1, "numerSeryjny": "XM-2024-0042", "dataZakupu": "2024-05-01",
  "strefaId": 1, "bateria": 80, "szerokosc": 52.2297, "dlugosc": 21.0122, "status": "dostepna" }
```

| Field | Rules |
|---|---|
| `kodQr` | optional; letters, digits, `-`, `_`, ≤ 32 chars. Omitted → next `SC-NNNN` (highest numeric suffix of existing `SC-<digits>` codes + 1, 4 digits, generated inside the insert transaction) |
| `modelId`, `strefaId` | required, must exist |
| `numerSeryjny` | required, ≤ 64 chars |
| `dataZakupu` | required, `yyyy-MM-dd`, not in the future |
| `bateria` | required, 0–100 |
| `szerokosc`, `dlugosc` | required, −90..90 / −180..180 |
| `status` | optional, default `dostepna`; only `dostepna`, `do_naladowania`, `w_serwisie` (`w_uzyciu` and `zarezerwowana` need a user/ride) |

- `201` – the created scooter, with `Location: …/api/admin/scooters/{id}`; a `historia_statusow` row (`null → status`, note "Dodanie hulajnogi") is written.
- `400 WALIDACJA` – `pola` names every invalid field (unknown `modelId`/`strefaId` included).
- `409 KONFLIKT` – code or serial already used (code compared case-insensitively); `pola` has `kodQr` and/or
  `numerSeryjny`.

### `PUT /api/admin/scooters/{id}`

Full update, same body and validation as `POST`, except that an omitted `kodQr` keeps the current code. The status is
**not** changed here: a `status` that differs from the current one → `400` (`pola.status`); use the endpoint below.
`200` – updated scooter; `400`, `404`, `409` as above (a scooter's own code/serial never clash with itself).

### `DELETE /api/admin/scooters/{id}`

- `204` – deleted (its status history goes with it).
- `404` – unknown id.
- `409 KONFLIKT` – the scooter is `w_uzyciu` or has an active ride; **or** it has any historical rides
  (*"Hulajnoga ma historię przejazdów – zmień status na W serwisie zamiast usuwać."*, rides are `RESTRICT` by FK);
  **or** fault reports / service tasks still reference it. Nothing is deleted in these cases.

### `PATCH /api/admin/scooters/{id}/status`

Request `{ "status": "w_serwisie", "notatka": "Wymiana hamulca" }` (`notatka` optional, ≤ 500 chars). Allowed
changes (`service/StatusTransitions`, reused by the service endpoints):

| From | To |
|---|---|
| `dostepna` | `zarezerwowana`, `w_uzyciu`, `do_naladowania`, `w_serwisie` |
| `w_uzyciu` | `dostepna`, `do_naladowania` |
| `do_naladowania` | `dostepna`, `w_serwisie` |
| `w_serwisie` | `dostepna`, `do_naladowania` |
| `zarezerwowana` | `dostepna`, `w_uzyciu` |

An expired reservation counts as `dostepna`. On top of the table, an **administrator** cannot set by hand
`w_uzyciu` (only starting a ride does) or `zarezerwowana` (needs a client), and cannot move a scooter that has an
active ride. Leaving `zarezerwowana` clears the reservation.

- `200` – the updated scooter; a `historia_statusow` row (`encja = 'hulajnoga'`, `zmienil_id` = the admin, `notatka`) is written
  in the same transaction.
- `400 WALIDACJA` – missing/unknown `status`, `notatka` too long.
- `404` – unknown id.
- `409 KONFLIKT` – same status, transition not allowed, manual `w_uzyciu`/`zarezerwowana`, active ride, or the status
  changed concurrently.

### `GET /api/admin/scooters/{id}/history`

Status history, newest first (`zmieniono` desc), paged (`strona`, `liczba`). `404` for an unknown id.

```json
{ "elementy": [ { "id": 31, "zStatusu": "dostepna", "naStatus": "w_serwisie",
    "zmienil": { "id": 1, "login": "admin" }, "notatka": "Wymiana hamulca", "zmieniono": "2025-03-04T10:00:00" } ],
  "strona": 1, "liczba": 20, "razem": 1 }
```

`zStatusu` is `null` for the creation entry; `zmienil` is `null` when the author is unknown.

### `GET /api/admin/models`, `GET /api/admin/zones`

Lookups for the scooter form; plain arrays.

```json
[ { "id": 1, "producent": "Xiaomi", "nazwa": "Mi 4", "maxPredkosc": 25, "zasiegKm": 30 } ]
```

Models are ordered by manufacturer and name.

```json
[ { "id": 1, "nazwa": "Centrum", "typ": "parkowanie",
    "wielokat": [[51.11, 17.03], [51.12, 17.04], [51.11, 17.05]], "liczbaHulajnog": 3 } ]
```

Zones are ordered by name. Each element has the fields `id`, `nazwa`, `typ` (unchanged for the form) plus `wielokat`
and `liczbaHulajnog`, the same as `GET /api/zones`. Zone create, update and delete are documented under
*Admin – pricing & zones*.

```bash
curl -b jar 'http://localhost:8080/scootify/api/admin/scooters?q=XM-2024&status=dostepna'
curl -c jar -b jar -X PATCH -H 'X-Requested-With: XMLHttpRequest' -H 'Content-Type: application/json' \
  -d '{"status":"w_serwisie","notatka":"Wymiana hamulca"}' http://localhost:8080/scootify/api/admin/scooters/7/status
```

## Admin – dashboard & rentals

All endpoints below require the `administrator` role (`401 NIEZALOGOWANY` when logged out, `403 BRAK_UPRAWNIEN` for
other roles). Times are `yyyy-MM-dd'T'HH:mm:ss` (Europe/Warsaw), money is PLN rounded to 2 dp.

### `GET /api/admin/dashboard`

- `200` – `{ kpi, rozkladStatusow, biezaceZgloszenia }`:
  - `kpi.wUzyciu | dostepne | wSerwisie | doNaladowania | zarezerwowane` – scooter counts per status.
  - `kpi.przychodDzis | przychodWczoraj` – sum of the **absolute** `kwota` of `transakcje` of type `przejazd`, `kara`
    and `pakiet` created on that calendar day (top-ups are not revenue).
  - `kpi.noweZgloszeniaDzis` – fault reports created today. `kpi.krytyczneBaterie` – scooters with battery < 10 %.
  - `rozkladStatusow` – always all five statuses, in the order `dostepna, zarezerwowana, w_uzyciu, do_naladowania,
    w_serwisie`.
  - `biezaceZgloszenia` – top 5 unresolved reports (`status ≠ rozwiazane`): `pilne` → `wysoki` → `sredni` → `niski`,
    oldest first within a priority.

```json
{ "kpi": { "wUzyciu": 12, "dostepne": 40, "wSerwisie": 3, "doNaladowania": 5, "zarezerwowane": 2,
           "przychodDzis": 412.5, "przychodWczoraj": 380.0, "noweZgloszeniaDzis": 2, "krytyczneBaterie": 4 },
  "rozkladStatusow": [ { "status": "dostepna", "liczba": 40 }, { "status": "zarezerwowana", "liczba": 2 },
                       { "status": "w_uzyciu", "liczba": 12 }, { "status": "do_naladowania", "liczba": 5 },
                       { "status": "w_serwisie", "liczba": 3 } ],
  "biezaceZgloszenia": [ { "id": 7, "hulajnoga": { "id": 2, "kodQr": "SC-002" }, "kategoria": "hamulec",
                          "priorytet": "pilne", "utworzono": "2026-05-04T12:30:00" } ] }
```

### `GET /api/admin/rentals`

Paged list of rides (all users). Query params (all optional):

| param | meaning |
|---|---|
| `status` | `aktywny`, `zakonczony`, `nieoplacony` or `anulowany` (exact ride status) |
| `q` | case-insensitive substring of the client's name or e-mail, or of the scooter's `kodQr` (≤ 100 chars; `%`/`_` are literal) |
| `od`, `do` | `YYYY-MM-DD`, inclusive range on the ride's start; `od` must not be after `do` |
| `sort` | `rozpoczecie` (default `-rozpoczecie`), `koszt`, `czas`; prefix `-` = descending; ties → newest first |
| `strona`, `liczba` | standard pagination |

- `200` – `Page<Rental>`. `numer` is `W-` + the ride id zero-padded to 6 digits. `czasSek` is the ride length (still
  running rides: up to now; cancelled rides without an end: `0`). `koszt` = fare + extra fees. `klient.imieNazwisko`
  falls back to the login for accounts without a name; `klient.email` may be `null`.
- `400 WALIDACJA` – invalid `status`/`sort`/`od`/`do`/`q` or pagination (details in `pola`).

```json
{ "elementy": [ { "id": 123, "numer": "W-000123",
                  "klient": { "id": 9, "imieNazwisko": "Anna Nowak", "email": "anna@example.com" },
                  "hulajnoga": { "id": 2, "kodQr": "SC-002" }, "rozpoczecie": "2026-05-04T09:00:00",
                  "czasSek": 1800, "koszt": 17.5, "status": "nieoplacony" } ],
  "strona": 1, "liczba": 20, "razem": 1 }
```

### `GET /api/admin/rentals.csv`

Same filters as above (`status`, `q`, `od`, `do`, `sort`); `strona`/`liczba` are ignored – at most **10 000** rows are
exported. Response: `text/csv; charset=UTF-8` with a UTF-8 BOM, `Content-Disposition: attachment;
filename="wypozyczenia-YYYY-MM-DD.csv"` (today's date). Format for Excel PL: `;` separator, CRLF line ends,
RFC-4180 quoting (fields containing `;`, `"` or a line break are quoted, `"` doubled), costs with a decimal comma.
Formula-injection guard: any text value starting with `=`, `+`, `-`, `@`, tab or CR gets a leading `'`.
Invalid filters return the usual JSON `400 WALIDACJA`.

```text
Numer;Klient;E-mail;Hulajnoga;Rozpoczęcie;Czas (s);Koszt (PLN);Status
W-000123;Anna Nowak;anna@example.com;SC-002;2026-05-04T09:00:00;1800;17,50;nieoplacony
```

## Admin – users

All endpoints below require the `administrator` role (`401 NIEZALOGOWANY` when logged out, `403 BRAK_UPRAWNIEN` for
other roles, also on writes without `X-Requested-With`). `rola` is `klient | serwisant | administrator`.
Passwords and salts are never returned.

Safety rules (enforced in one database transaction, so concurrent requests cannot break them):

- nobody blocks, demotes or deletes **their own** account → `409 OPERACJA_NA_SOBIE`;
- the **last active administrator** (not blocked, role `administrator`) cannot be blocked, demoted or deleted → `409 KONFLIKT`;
- a user with a **running ride** (`aktywny` / `wstrzymany`) cannot be blocked → `409 KONFLIKT`;
- blocking releases the user's reserved scooters (status `dostepna`, with a `historia_statusow` row);
- a blocked user gets `403` on every request except logout; a role change applies on the user's **next request**.

### `GET /api/admin/users?q=&rola=&zablokowany=&strona=&liczba=`

Paged list. All params optional:

| param | meaning |
|---|---|
| `q` | case-insensitive substring of name, login, e-mail or phone (≤ 100 chars). Works for Polish letters (`ŁUKASZ` finds `Łukasz`); `%` and `_` are literal characters |
| `rola` | `klient`, `serwisant` or `administrator` |
| `zablokowany` | `true` or `false` |
| `strona`, `liczba` | standard pagination |

- `200` – `Page<AdminUser>`; ordered by id. `liczbaPrzejazdow` is the number of rides, `ostatniPrzejazd` the start of
  the latest ride (`null` if none).
- `400 WALIDACJA` – invalid `rola`, `zablokowany`, `q` or pagination (details in `pola`).

```json
{ "elementy": [ { "id": 9, "login": "anna@example.com", "imieNazwisko": "Anna Nowak", "email": "anna@example.com",
                  "telefon": "+48 500 100 200", "rola": "klient", "saldo": 12.5, "zablokowany": false,
                  "utworzono": "2026-03-01T10:00:00", "liczbaPrzejazdow": 4,
                  "ostatniPrzejazd": "2026-05-04T09:00:00" } ],
  "strona": 1, "liczba": 20, "razem": 1 }
```

### `GET /api/admin/users/{id}`

- `200` – the `AdminUser` fields plus `przejazdy` (last 10 rides: `id, rozpoczecie, zakonczenie, status, koszt,
  hulajnoga {id, kodQr}`) and `transakcje` (`liczba`, `suma` = sum of signed amounts, `ostatnia` = latest time).
- `404 NIE_ZNALEZIONO` – unknown id (or not a number).

### `POST /api/admin/users`

Body: `{ "imieNazwisko", "email", "telefon", "haslo", "rola" }`. Same rules as registration: name 3–80 characters,
valid e-mail (≤ 120), phone 9–15 digits (optional `+`), password 12–128 characters. The account is created like a
registered one: `login` is the e-mail in lower case, so it can log in with its e-mail. Balance 0.

- `201` – the created `AdminUser`, with `Location: …/api/admin/users/{id}` (with `liczbaPrzejazdow: 0`, `ostatniPrzejazd: null`).
- `400 WALIDACJA` – invalid fields (`pola`); a field of the wrong JSON type is also reported in `pola`.
- `409 KONFLIKT` – e-mail already used (`pola.email`).

```json
{ "imieNazwisko": "Piotr Serwis", "email": "piotr@example.com", "telefon": "+48 600 700 800",
  "haslo": "correct-horse-battery", "rola": "serwisant" }
```

### `PATCH /api/admin/users/{id}`

Body: any of `{ "zablokowany": true|false, "rola": "klient"|"serwisant"|"administrator" }`; at least one field.

- `200` – the updated `AdminUser`.
- `400 WALIDACJA` – no field, wrong JSON type, or unknown role (`pola`).
- `404 NIE_ZNALEZIONO` – unknown id.
- `409 OPERACJA_NA_SOBIE` – own account (block or demotion).
- `409 KONFLIKT` – last active administrator, or blocking a user with a running ride.

### `DELETE /api/admin/users/{id}`

- `204` – deleted.
- `404 NIE_ZNALEZIONO` – unknown id.
- `409 OPERACJA_NA_SOBIE` – own account.
- `409 KONFLIKT` – last active administrator, or the account has any history (rides, transactions, reports, tasks,
  reservations, status history): `"Użytkownik ma historię – zablokuj konto zamiast usuwać."` Block the account instead.

## Admin – pricing & zones

All endpoints below require the `administrator` role (`401 NIEZALOGOWANY` when logged out, `403 BRAK_UPRAWNIEN` for
other roles, also on writes without `X-Requested-With`). Validation errors are `400 WALIDACJA` with the field in
`pola`; a JSON field of the wrong type is reported the same way.

### Pricing – `/api/admin/pricing`

`typ` is `minutowy` (price per minute), `pakiet` (minutes valid for `waznoscDni` days) or `abonament` (valid for
`waznoscDni` days). Fields that do not apply to the type must be `null`.

| field | rule |
|---|---|
| `nazwa` | required, 1–80 characters (trimmed) |
| `typ` | required: `minutowy`, `pakiet`, `abonament` |
| `cena` | required, number 0–10 000, at most 2 decimal places (`minutowy`: price per minute) |
| `oplataOdblokowanie` | optional, default `0`; number 0–10 000, at most 2 decimal places |
| `minuty` | `pakiet` only: required, integer 1–100 000; `null` for other types |
| `waznoscDni` | `pakiet` and `abonament`: required, integer 1–3 650; `null` for `minutowy` |
| `opis` | optional, up to 500 characters; `null` or blank = none |
| `cechy` | optional list of up to 10 texts, each 1–120 characters; default `[]` |
| `wyrozniony` | optional, default `false`; only one entry can be featured |
| `aktywny` | optional, default `true` |
| `kolejnosc` | optional integer 0–1000, default `0` (display order) |

- `GET /api/admin/pricing` – `200`, array of all entries (inactive included) ordered by `kolejnosc`, `id`.
- `POST /api/admin/pricing` – body with the fields above; `201` + the created entry.
- `PUT /api/admin/pricing/{id}` – full update with the same body (omitted optional fields take their defaults);
  `200` + the entry.
- `PATCH /api/admin/pricing/{id}` – body `{ "aktywny": true|false }` (required); `200` + the entry.
- No `DELETE`: `405 METODA_NIEDOZWOLONA`. Unknown or non-numeric id: `404 NIE_ZNALEZIONO`.

Entry shape:

```json
{ "id": 2, "nazwa": "Pakiet 60", "typ": "pakiet", "cena": 25.0, "oplataOdblokowanie": 0.0,
  "minuty": 60, "waznoscDni": 30, "opis": null, "cechy": ["Bez zobowiązań"], "wyrozniony": true,
  "aktywny": true, "kolejnosc": 1 }
```

Rules (checked in the same database transaction as the write):

- **One featured entry.** Setting `wyrozniony: true` on an entry clears it on all others.
- **Last active minute tariff.** Without an active `minutowy` entry rides would be free, so deactivating the last
  active `minutowy` entry (or changing its type) → `409 KONFLIKT` (`pola.aktywny` or `pola.typ`). Several active
  `minutowy` entries are allowed; the public settlement uses the first one in `kolejnosc` order.
- **Type after a purchase.** Changing `typ` of an entry that a customer has already bought (a row in
  `pakiety_uzytkownika`) → `409 KONFLIKT` (`pola.typ`). Other fields can still change.

```bash
curl -c jar -b jar -X POST -H 'X-Requested-With: XMLHttpRequest' -H 'Content-Type: application/json' \
  -d '{"nazwa":"Pakiet 60","typ":"pakiet","cena":25,"minuty":60,"waznoscDni":30,"wyrozniony":true}' \
  http://localhost:8080/scootify/api/admin/pricing
```

### Zones – `/api/admin/zones`

Zone `typ` is `parkowanie`, `popyt` or `obszar`. `wielokat` is the polygon as a list of `[lat, lng]` pairs
(`lat` −90…90, `lng` −180…180, finite numbers): 3 to 200 points, at least 3 different points, and a non-zero area
(points on one straight line are refused). A closing repeat of the first point is allowed.

| field | rule |
|---|---|
| `nazwa` | required, 1–100 characters (trimmed), unique (another zone with the same name → `409 KONFLIKT`, `pola.nazwa`) |
| `typ` | required: `parkowanie`, `popyt`, `obszar` |
| `wielokat` | required, rules above |

- `GET /api/admin/zones` – the lookup used by the scooter form (see *Admin – fleet*); `200`, array ordered by name.
- `POST /api/admin/zones` – `201` + the created zone.
- `PUT /api/admin/zones/{id}` – full update, `200` + the zone.
- `DELETE /api/admin/zones/{id}` – `204`. Refused with `409 KONFLIKT` while any scooter is assigned to the zone or
  any service task (any status) targets it; `404` for an unknown id.

Zone shape (also used by the public `GET /api/zones`):

```json
{ "id": 4, "nazwa": "Rynek", "typ": "obszar",
  "wielokat": [[51.11, 17.03], [51.12, 17.04], [51.11, 17.05]], "liczbaHulajnog": 0 }
```

`liczbaHulajnog` is computed; it is `0` for a new zone. A zone created or changed here appears in `GET /api/zones`
at once.

```bash
curl -c jar -b jar -X POST -H 'X-Requested-With: XMLHttpRequest' -H 'Content-Type: application/json' \
  -d '{"nazwa":"Rynek","typ":"obszar","wielokat":[[51.11,17.03],[51.12,17.04],[51.11,17.05]]}' \
  http://localhost:8080/scootify/api/admin/zones
```

## Service – tasks & map

All four endpoints need a `serwisant` or an `administrator` (`401` anonymous, `403` other roles and blocked accounts).
Non-GET calls need the CSRF header; `POST …/complete` needs `Content-Type: application/json`.

**Reads run the automatic rules first.** `TaskGenerator` is idempotent: it adds a task only where none is open yet, so
repeated runs change nothing. It runs at application start, after a ride ends, after a report is created and before
each read of the endpoints below.

- battery below 20 % and no open `bateria` task → `bateria`, priority `wysoki` below 10 %, otherwise `sredni`;
- unresolved report (`nowe`, `przypisane`, `w_naprawie`) without any `naprawa` task → `naprawa` with the report's
  priority and assignee (a reopened report keeps its closed task, as in #32);
- `dostepna` or `do_naladowania` scooter outside every `obszar` and `parkowanie` zone, without an open `poza_strefa`
  task → `poza_strefa`, priority `sredni`.

Each task the rules create gets one `historia_statusow` row (`encja = zadanie`, no previous status → `otwarte`).

**`ServiceTask`** object (returned by the list, `start` and `complete`):

```json
{ "id": 12, "typ": "bateria", "priorytet": "wysoki", "status": "otwarte",
  "hulajnoga": { "id": 3, "kodQr": "SC-003", "bateria": 8, "szerokosc": 52.23, "dlugosc": 21.01, "status": "do_naladowania" },
  "hulajnogi": [], "zgloszenie": null, "strefaDocelowa": null, "odleglosc": 412,
  "notatka": "Niski poziom baterii (8%)", "utworzono": "2026-05-04T12:30:00", "wykonano": null, "przypisany": null }
```

| Field | Notes |
|---|---|
| `hulajnoga` | the scooter (`id`, `kodQr`, `bateria`, `szerokosc`, `dlugosc`, `status` = the scooter's own status); `null` for relocations |
| `hulajnogi` | relocations only: `[ { "hulajnoga": {…}, "status": "do_pobrania" \| "w_vanie" \| "dostarczona" } ]`, otherwise `[]` |
| `zgloszenie` | `{ id, kategoria }` of the report, or `null` |
| `strefaDocelowa` | `{ id, nazwa }` of the target zone, or `null` |
| `przypisany` | `{ id, imieNazwisko }` or `null` (unassigned) |
| `odleglosc` | metres from `lat`/`lng`; for relocations the nearest vehicle not yet delivered; `null` without a point |
| `notatka`, `utworzono`, `wykonano` | ISO local times; `wykonano` is set when `wykonane` |

### `GET /api/service/tasks?status=&typ=&moje=&lat=&lng=&strona=&liczba=`

Paged (`Page<ServiceTask>`) in the order below. Every serwisant sees every task, assigned or not.

| param | meaning |
|---|---|
| `status` | `otwarte` \| `w_toku` \| `wykonane`. Absent: the open tasks (`otwarte` and `w_toku`) |
| `typ` | `bateria` \| `naprawa` \| `relokacja` \| `poza_strefa` \| `przeglad` |
| `moje` | `true`: only tasks assigned to the caller; `false` or absent: all |
| `lat`, `lng` | a point, both or neither (`lat` −90…90, `lng` −180…180). Adds `odleglosc` and orders by it inside a priority |
| `strona`, `liczba` | standard pagination (`liczba` default 20, max 100) |

**Order**: priority `pilne` → `wysoki` → `sredni` → `niski`; then distance ascending (no distance last); then oldest
first (`utworzono`), then `id`.

- `200` – `Page<ServiceTask>`.
- `400 WALIDACJA` – `pola` names `status`, `typ`, `moje`, `lat`, `lng` (a lone `lat` or `lng` is refused).

```bash
curl -b jar 'http://localhost:8080/scootify/api/service/tasks?lat=52.23&lng=21.01&moje=false&liczba=50'
```

### `POST /api/service/tasks/{id}/start`

No body. The task must be `otwarte` or `w_toku`:

- an unassigned `otwarte` task becomes `w_toku` and is assigned to the caller; one `historia_statusow` row
  (`otwarte → w_toku`, by the caller);
- the same assignee starting a task already `w_toku` gets `200` with the task unchanged (no new history row).

- `200` – the `ServiceTask`.
- `404 NIE_ZNALEZIONO` – unknown or non-numeric id.
- `409 KONFLIKT` – the task is assigned to someone else (even if it is only `otwarte`), or it is `wykonane` / `anulowane`.

### `POST /api/service/tasks/{id}/complete`

Body: a JSON object, `{}` or `{ "notatka": "Wymieniono hamulec" }`. `notatka` is optional, trimmed, ≤ 500 characters
(blank = none). The note is written to the status history row of the completion; the task's own `notatka` stays.

Rules, checked in this order:

1. the task must be `w_toku` – otherwise `409` (not started, or already finished);
2. it must be assigned to the caller – otherwise `403`;
3. only `przeglad` and `poza_strefa` can be completed here. `bateria`, `naprawa` and `relokacja` are closed by their own
   steps (#42, #43) – `409` for now;
4. a `poza_strefa` scooter is first moved to the centroid of the nearest `parkowanie` zone (`szerokosc`, `dlugosc`,
   `strefa_id` of the scooter change). Without any parking zone: `409`.

One `historia_statusow` row (`w_toku → wykonane`). Returns `200` with the task (`status: "wykonane"`, `wykonano` set).

- `400 WALIDACJA` – body not a JSON object or no `application/json`; `notatka` not a string or longer than 500 (`pola.notatka`).
- `403 BRAK_UPRAWNIEN` – the task is assigned to another serwisant. `404` / `409` as above.

```bash
curl -c jar -b jar -X POST http://localhost:8080/scootify/api/service/tasks/12/complete \
  -H 'X-Requested-With: XMLHttpRequest' -H 'Content-Type: application/json' -d '{"notatka":"Przegląd OK"}'
```

### `GET /api/service/summary`

Today's progress (Europe/Warsaw day), the open tasks per kind and the shift:

```json
{ "wykonaneDzis": 4, "wszystkieDzis": 11,
  "liczniki": { "bateria": 3, "usterki": 1, "pozaStrefa": 2, "relokacja": 0 },
  "zmiana": { "od": "08:00", "do": "16:00", "van": "KR 4521S" } }
```

- `wykonaneDzis` – tasks of any type completed today.
- `wszystkieDzis` – tasks still open (`otwarte`, `w_toku`) plus those completed today (the day's workload).
- `liczniki` – open tasks per kind: `bateria`, `usterki` (= `naprawa`), `pozaStrefa` (= `poza_strefa`), `relokacja`.
- `zmiana` – static configuration of the shift, not stored in the database.

`200` only; `401`/`403` as above.

### `GET /api/service/map`

Scooters that need intervention, and all zones for the map:

```json
{ "hulajnogi": [ { "id": 3, "kodQr": "SC-003", "bateria": 8, "szerokosc": 52.23, "dlugosc": 21.01,
                   "status": "do_naladowania", "powod": "bateria" } ],
  "strefy": [ { "id": 1, "nazwa": "Centrum", "typ": "parkowanie",
                "wielokat": [[52.225, 21.005], [52.225, 21.015], [52.235, 21.015], [52.235, 21.005]] } ] }
```

- `hulajnogi` – a scooter with an open task of kind `bateria`, `naprawa`, `poza_strefa`, or a relocation vehicle that is
  not delivered yet. Each scooter appears once; `powod` is the strongest reason: `usterka` (`naprawa`) >
  `relokacja` > `poza_strefa` > `bateria`.
- `strefy` – all zones; `wielokat` lists the vertices as `[lat, lng]`.

`200` only; `401`/`403` as above.

## Service – on-site actions

Work of the service team on one scooter, found by its QR code (or id). All endpoints need a `serwisant` or an
`administrator` (`401` anonymous, `403` other roles and blocked accounts). Non-GET calls need the CSRF header; the
calls with a body need `Content-Type: application/json`. Every action is one transaction and writes its
`historia_statusow` rows (scooter `encja = hulajnoga`, task `zadanie`, report `zgloszenie`).

**`ScooterDetail`** object (returned by `by-code`, `battery-swap` and `pickup`):

```json
{ "id": 3, "kodQr": "SC-0003", "status": "do_naladowania", "bateria": 8, "szerokosc": 52.23, "dlugosc": 21.01,
  "model": { "id": 1, "producent": "Xiaomi", "nazwa": "Mi 4" },
  "strefa": { "id": 1, "nazwa": "Centrum" },
  "zadania": [ { "id": 12, "typ": "bateria", "priorytet": "wysoki", "status": "otwarte", "...": "as in GET /api/service/tasks" } ],
  "zgloszenia": [ { "id": 7, "kategoria": "opona", "opis": "Przebita", "priorytet": "wysoki", "status": "przypisane",
                    "niezdatna": true, "przypisany": { "id": 5, "imieNazwisko": "Kasia K." },
                    "utworzono": "2026-05-04T10:15:00" } ] }
```

- `zadania` – open tasks (`otwarte`, `w_toku`) that concern the scooter: its own, and relocations that still carry it
  (not delivered). Same `ServiceTask` objects as the task list.
- `zgloszenia` – unresolved reports (`status <> rozwiazane`), oldest first; `przypisany` is `null` when nobody holds it.

### `GET /api/service/scooters/by-code/{kodQr}`

Looks the scooter up by its QR code. The automatic task rules run first (as on `GET /api/service/tasks`).

- `200` – `ScooterDetail`.
- `404 NIE_ZNALEZIONO` – no scooter with this code.

```bash
curl -b jar http://localhost:8080/scootify/api/service/scooters/by-code/SC-0003
```

### `POST /api/service/scooters/{id}/battery-swap`

No body. Rules:

- battery becomes `100`;
- `do_naladowania` → `dostepna`; any other status is kept (a scooter in `w_serwisie` stays there);
- open `bateria` tasks of the scooter become `wykonane` (`wykonano` = now; an unassigned task is assigned to the caller,
  an assigned one keeps its assignee), one history row each with the note `Wymiana baterii`;
- one scooter history row (`z_statusu` → `na_status`, note `Wymiana baterii`), also when the status is unchanged.

- `200` – `ScooterDetail`.
- `404 NIE_ZNALEZIONO` – unknown id.
- `409 KONFLIKT` – the scooter is `w_uzyciu` (in a ride); nothing changes.

```bash
curl -c jar -b jar -X POST http://localhost:8080/scootify/api/service/scooters/3/battery-swap \
  -H 'X-Requested-With: XMLHttpRequest' -H 'Content-Type: application/json'
```

### `POST /api/service/scooters/{id}/pickup`

No body. The scooter goes to the workshop:

- `dostepna` or `do_naladowania` → `w_serwisie` (one scooter history row, note `Odbiór do serwisu`);
- already `w_serwisie` → unchanged, no history row;
- every unresolved report of the scooter in `przypisane` → `w_naprawie` (one report history row each, same note).
  Reports in `nowe` are not assigned yet and stay as they are.

- `200` – `ScooterDetail`.
- `404 NIE_ZNALEZIONO` – unknown id.
- `409 KONFLIKT` – the scooter is `w_uzyciu` (in a ride) or in a status that cannot go to `w_serwisie` (e.g.
  `zarezerwowana`).

### `POST /api/service/scooters/{id}/tests`

Body: `{ "test": "sygnal" }` – one of `sygnal`, `swiatla`, `blokada`, `hamulec`.

The result is simulated: a run passes with 85 % probability. `hamulec` always fails (`blad`) while the scooter has an
unresolved fault report of category `hamulec`. Each run is stored in `diagnostyka` (test, result, serwisant, time).
The scooter's status does not change.

```json
{ "test": "hamulec", "wynik": "blad",
  "komunikat": "Test hamulca nie został zaliczony – otwarte zgłoszenie usterki hamulca.",
  "wykonano": "2026-05-06T09:41:12" }
```

- `200` – the result above; `wynik` is `ok` or `blad`.
- `400 WALIDACJA` – `pola.test` when the name is missing, not a string or not one of the four.
- `404 NIE_ZNALEZIONO` – unknown scooter.

### `GET /api/service/scooters/{id}/tests?strona=&liczba=`

Diagnostic history of the scooter, newest first, paged (`Page<WpisDiagnostyki>`):

```json
{ "elementy": [ { "id": 31, "test": "hamulec", "wynik": "blad",
                  "serwisant": { "id": 5, "imieNazwisko": "Kasia K." }, "wykonano": "2026-05-06T09:41:12" } ],
  "strona": 1, "liczba": 20, "razem": 1 }
```

- `200` – `Page<WpisDiagnostyki>`; `400 WALIDACJA` for bad `strona`/`liczba`; `404` for an unknown scooter.

### `PATCH /api/service/reports/{id}`

Body: `{ "status": "przyjete", "notatka": "…" }`. `status` is required; `notatka` is optional (trimmed, ≤ 500
characters, written to the history row of this change).

| `status` (service) | stored status | who / from |
|---|---|---|
| `przyjete` | `nowe` → `przypisane` | a new report; the caller becomes the assignee, open `naprawa` tasks follow |
| `w_naprawie` | `przypisane` → `w_naprawie` | the assignee |
| `naprawione` | `w_naprawie` → `rozwiazane` | the assignee; closes the open `naprawa` tasks (`wykonane`); see below |

Rules, checked in this order:

1. the report must be assigned to the caller, or unassigned (otherwise `403`);
2. the new status must differ from the current one, and the transition must be allowed (`nowe → przypisane`,
   `przypisane → w_naprawie`, `w_naprawie → rozwiazane`) – otherwise `409`. A resolved report is reopened by an
   administrator only (`409`);
3. after `przyjete` the report is assigned to the caller; any other change needs the caller as assignee (`409`).

**Finishing a repair** (`naprawione`): when the scooter is `w_serwisie` and it has no other unresolved report, it is
released – `dostepna`, or `do_naladowania` when its battery is below 20 % (the rule of the fault-report workflow). With
another unresolved report of the scooter, it stays `w_serwisie`.

- `200` – the staff view of the report, as `GET /api/reports/{id}` (with the `historia` list).
- `400 WALIDACJA` – `pola.status` (missing or not one of the three), `pola.notatka` (longer than 500 characters).
- `403 BRAK_UPRAWNIEN` – the report is assigned to another serwisant.
- `404 NIE_ZNALEZIONO` – unknown report id.
- `409 KONFLIKT` – status unchanged, transition not allowed, report resolved, or the report is not yours yet.

```bash
curl -c jar -b jar -X PATCH http://localhost:8080/scootify/api/service/reports/7 \
  -H 'X-Requested-With: XMLHttpRequest' -H 'Content-Type: application/json' \
  -d '{"status":"naprawione","notatka":"Wymieniono oponę"}'
```

## Service – relocation

A relocation is a service task of type `relokacja` with one target zone and up to a few vehicles (created by
`POST /api/admin/tasks`). Each vehicle goes `do_pobrania → w_vanie → dostarczona`; the task becomes `wykonane` when the
last vehicle is delivered.

All three endpoints need a `serwisant` or an `administrator` (`401` anonymous, `403` other roles and blocked accounts).
Pickup and delivery also need the task to be **started by the caller** (`POST /api/service/tasks/{id}/start`) – the
same rule as `complete`: `409` when not started or already finished, `403` when another serwisant holds it. A task
that is not a relocation, or a scooter that is not a vehicle of the task, is `404`.

### `GET /api/service/relocations/{taskId}`

```json
{ "zadanie": { "id": 12, "typ": "relokacja", "priorytet": "wysoki", "status": "w_toku", "hulajnoga": null,
               "hulajnogi": [ { "hulajnoga": { "id": 3, "kodQr": "SC-003", "bateria": 80, "szerokosc": 52.4, "dlugosc": 21.2, "status": "w_serwisie" }, "status": "w_vanie" } ],
               "zgloszenie": null, "strefaDocelowa": { "id": 1, "nazwa": "Centrum" }, "odleglosc": null,
               "notatka": null, "utworzono": "2026-05-04T12:30:00", "wykonano": null,
               "przypisany": { "id": 7, "imieNazwisko": "Kasia Nowak" } },
  "strefaDocelowa": { "id": 1, "nazwa": "Centrum", "wielokat": [[52.225, 21.005], [52.225, 21.015], [52.235, 21.015], [52.235, 21.005]],
                      "srodek": [52.23, 21.01] },
  "pojazdy": [ { "hulajnoga": { "id": 3, "kodQr": "SC-003", "bateria": 80, "szerokosc": 52.4, "dlugosc": 21.2, "status": "w_serwisie" },
                 "status": "w_vanie", "zdjecie": null } ],
  "checklista": [ { "klucz": "nie_blokuje_chodnika", "opis": "Nie blokuje chodnika ani przejścia" },
                  { "klucz": "stoi_pionowo", "opis": "Hulajnoga stoi pionowo" },
                  { "klucz": "w_strefie", "opis": "GPS: pojazd w strefie docelowej" } ] }
```

- `zadanie` – the task as in `GET /api/service/tasks` (its `hulajnogi` are the vehicles).
- `strefaDocelowa` – `wielokat` as `[lat, lng]` vertices; `srodek` is the centroid `[lat, lng]` (`null` for an empty
  polygon). `null` when the zone no longer exists.
- `pojazdy[].status` – `do_pobrania`, `w_vanie` or `dostarczona`; `zdjecie` – URL of the control photo
  (`/api/uploads/{name}`, staff only) once delivered, otherwise `null`.
- `checklista` – the three keys the deliverer confirms, with the UI copy.

- `200` – the relocation; `404 NIE_ZNALEZIONO` – unknown or non-numeric id, or the task is not a relocation.

### `POST /api/service/relocations/{taskId}/vehicles/{scooterId}/pickup`

No body. The vehicle goes into the van (`do_pobrania → w_vanie`). The scooter becomes `w_serwisie`, with one
`historia_statusow` row (`dostepna` or `do_naladowania → w_serwisie`, by the caller); a scooter already `w_serwisie`
is left as it is. A scooter that is `w_uzyciu` or `zarezerwowana` cannot be picked up.

- `200` – the `RelocationView` (as in the GET).
- `409 KONFLIKT` – not started or finished; the vehicle is not waiting for pickup; the scooter is in use or reserved.
- `403` / `404` as above.

```bash
curl -c jar -b jar -X POST -H 'X-Requested-With: XMLHttpRequest' -H 'Content-Type: application/json' \
  http://localhost:8080/scootify/api/service/relocations/12/vehicles/3/pickup
```

### `POST /api/service/relocations/{taskId}/vehicles/{scooterId}/deliver`

`multipart/form-data`, all four fields required:

| Field | Rules |
|---|---|
| `zdjecie` | control photo, JPEG or PNG, ≤ 5 MB; magic bytes and part `Content-Type` must agree; stored under a server-generated name |
| `szerokosc` | GPS latitude, −90…90 |
| `dlugosc` | GPS longitude, −180…180 |
| `checklista` | JSON array of keys: all of `nie_blokuje_chodnika`, `stoi_pionowo`, `w_strefie`, nothing else |

Checks, in order: the form (`400`), the task and the vehicle (`404`, `403`, `409` – the vehicle must be `w_vanie`), then
the point must lie inside the target zone polygon; otherwise **`422 POZA_STREFA`** with the distance to the zone centre
in the message. The photo file is removed when the request is refused.

On success, in one transaction:

- the vehicle becomes `dostarczona`, with the photo, the point, the checklist and the delivery time;
- the scooter gets the point and the target zone, status `dostepna`, and a `historia_statusow` row (`w_serwisie → dostepna`);
- when no vehicle of the task is left undelivered, the task becomes `wykonane` (`wykonano` set, history `w_toku → wykonane`).

- `200` – the `RelocationView`, `zadanie.status` tells whether the task is finished.
- `400 WALIDACJA` – not multipart, or `pola` names `zdjecie`, `szerokosc`, `dlugosc` or `checklista`.
- `409 KONFLIKT` – not in progress or finished; the vehicle is not in the van (not picked up, or already delivered).
- `422 POZA_STREFA` – the point is outside the target zone (`komunikat` contains the distance in metres).

```bash
curl -c jar -b jar -X POST -H 'X-Requested-With: XMLHttpRequest' \
  -F zdjecie=@parking.jpg;type=image/jpeg -F szerokosc=52.2301 -F dlugosc=21.0102 \
  -F 'checklista=["nie_blokuje_chodnika","stoi_pionowo","w_strefie"]' \
  http://localhost:8080/scootify/api/service/relocations/12/vehicles/3/deliver
```

```json
{ "blad": { "kod": "POZA_STREFA", "komunikat": "Hulajnoga jest poza strefą docelową „Centrum” (1112 m od jej środka).", "pola": {} } }
```

## Hulajnogi (REST z instrukcji etapu 3) – `/api/hulajnogi`

Odpowiednik przykładu `BooksApiServlet` z instrukcji etapu 3 (zasób „ksiazki” → „hulajnogi”). Serwer Node.js w
`node-api/` wystawia ten sam kontrakt. Servlet `ScooterRestServlet` czyta i zapisuje przez `ScooterApiRepository`
(bez warstwy serwisowej). Błędy mają standardową kopertę i kody z [Konwencji](#conventions), w tym `415` i `413`.

| Metoda i ścieżka | Dostęp | Sukces | Błędy |
|---|---|---|---|
| `GET /api/hulajnogi` | publiczny | `200` – tablica `Hulajnoga` (po `id`) | – |
| `GET /api/hulajnogi/{id}` | publiczny | `200` – `Hulajnoga` | `400` id nie jest dodatnią liczbą całkowitą · `404` „Nie znaleziono hulajnogi.” |
| `POST /api/hulajnogi` | serwisant lub administrator (sesja albo token [`Bearer`](#jwt-course-stage-4--apijwt)) | `201` + nagłówek `Location` + `Hulajnoga` | `401` brak sesji i tokenu · `401` `NIEPRAWIDLOWY_TOKEN` · `403` klient · `400` ID w adresie / walidacja / nieznany `modelId` lub `strefaId` · `415` · `413` |
| `PUT /api/hulajnogi/{id}` | serwisant lub administrator (sesja albo token [`Bearer`](#jwt-course-stage-4--apijwt)) | `200` + `Hulajnoga` | `400` brak ID w adresie / walidacja · `401` brak sesji i tokenu · `401` `NIEPRAWIDLOWY_TOKEN` · `403` · `404` nieznana hulajnoga · `415` · `413` |

Uwagi: `POST` i `PUT` wymagają nagłówka `X-Requested-With: XMLHttpRequest` (bez niego `403`, `ApiSecurityFilter`),
a zablokowani użytkownicy dostają `403`. Sesja jest sprawdzana przed odczytem treści. Zamiast sesji można wysłać token
`Bearer` z [`POST /api/jwt/login`](#post-apijwtlogin); wtedy zły lub wygasły token daje `401 NIEPRAWIDLOWY_TOKEN`. Pole `status` nie jest zapisywane
przez API: nowa hulajnoga dostaje status z bazy (`dostepna`), a `PUT` go nie zmienia.

**Treść `POST` i `PUT`** – obiekt JSON z dokładnie sześcioma polami. Inny klucz lub brakujący klucz → `400`,
nazwa pola w `pola`.

| Pole | Typ i reguły |
|---|---|
| `kodQr` | tekst, po obcięciu spacji 1–32 znaków, `[A-Za-z0-9_-]+`, unikalny (jak w `/api/admin/scooters`) |
| `modelId`, `strefaId` | dodatnia liczba całkowita, musi istnieć w `modele` / `strefy` |
| `bateria` | liczba całkowita 0–100 |
| `szerokosc` | liczba −90..90 |
| `dlugosc` | liczba −180..180 |

Naruszenie klucza obcego lub unikalności kodu QR → `400 WALIDACJA` „Sprawdź modelId, strefaId i unikalność kodQr.”.
Inne błędy bazy → `500 BLAD_SERWERA`.

**`Hulajnoga`** (odpowiedź):

```json
{ "id": 1, "kodQr": "HUL-001", "modelId": 1, "strefaId": 1, "bateria": 80, "status": "dostepna",
  "szerokosc": 52.2297, "dlugosc": 21.0122, "model": "Xiaomi Mi 4", "strefa": "Centrum" }
```

`model` to `producent || ' ' || nazwa`, `strefa` to nazwa strefy.

### `GET /api/hulajnogi` · `GET /api/hulajnogi/{id}`

```bash
curl http://localhost:8080/scootify/api/hulajnogi
curl http://localhost:8080/scootify/api/hulajnogi/1
```

### `POST /api/hulajnogi`

```bash
curl -i -c jar -b jar -X POST http://localhost:8080/scootify/api/hulajnogi \
  -H 'X-Requested-With: XMLHttpRequest' -H 'Content-Type: application/json' \
  -d '{"kodQr":"HUL-002","modelId":1,"strefaId":1,"bateria":90,"szerokosc":52.1,"dlugosc":21.0}'
```

```text
HTTP/1.1 201
Location: http://localhost:8080/scootify/api/hulajnogi/2
```

### `PUT /api/hulajnogi/{id}`

```bash
curl -i -c jar -b jar -X PUT http://localhost:8080/scootify/api/hulajnogi/2 \
  -H 'X-Requested-With: XMLHttpRequest' -H 'Content-Type: application/json' \
  -d '{"kodQr":"HUL-002","modelId":1,"strefaId":1,"bateria":55,"szerokosc":52.1,"dlugosc":21.0}'
```

Przykład błędu walidacji:

```json
{ "blad": { "kod": "WALIDACJA", "komunikat": "Popraw zaznaczone pola.", "pola": { "bateria": "Wartość musi być liczbą całkowitą od 0 do 100." } } }
```

## JWT (course stage 4) – `/api/jwt/*`

Część C etapu 4 kursu: token dostępowy JWT obok sesji. Sesje zostają na `/api/auth/*`. Tokeny działają tylko tam,
gdzie opisano poniżej. Implementacja: `JwtServlet` (endpointy), `auth/JwtService` (wystawianie i weryfikacja, biblioteka
Nimbus JOSE+JWT) i `ApiSecurityFilter` (nagłówek `Bearer`).

**Token** – JWT podpisany HS256, nagłówek `{"alg":"HS256","typ":"JWT"}`, claimy:

- `iss` = `scootify-node`, `aud` = `scootify-api` – te same wartości co w `node-api/`, więc token wystawiony w Javie
  weryfikuje się w Node i odwrotnie;
- `sub` = id użytkownika jako tekst, `uprawnienia` = `0` / `1` / `2` (informacyjnie);
- `iat`, `exp` = `iat` + 900 s (`expiresIn: 900`), `jti` = losowy UUID.

Weryfikacja: `alg` musi być `HS256` (token z `alg: none` ani z innym algorytmem jest odrzucany), zgodny podpis, `iss`,
`aud`, `exp` z tolerancją 5 s, `sub` będący dodatnią liczbą całkowitą.

**Klucz** – zmienna środowiskowa `JWT_SECRET_B64` (właściwość systemowa o tej samej nazwie ma pierwszeństwo): 32 losowe
bajty zapisane w Base64, czyli 44 znaki kończące się `=`. Ta sama wartość co w `node-api/`. Klucz jest czytany przy
pierwszym użyciu. Gdy zmiennej brakuje lub jest niepoprawna, endpointy tokenów i żądania z `Bearer` odpowiadają
`500 BLAD_SERWERA` (szczegóły w logu serwera), a reszta API działa jak dotąd.

**Gdzie działa `Bearer`** – nagłówek `Authorization: Bearer <token>` jest brany pod uwagę tylko na `GET /api/jwt/me`
oraz na `POST /api/hulajnogi` i `PUT /api/hulajnogi/{id}`. Na każdym innym endpoincie jest ignorowany i obowiązuje sesja. Publiczny
`GET /api/hulajnogi` ignoruje token. Wymóg nagłówka `X-Requested-With` dla zapisów pozostaje bez zmian.

**Rola i blokada** są czytane z bazy przy każdym żądaniu, nie z tokenu: zmiana roli albo zablokowanie konta działa od
następnego żądania, a usunięte konto dostaje `401`. Token nie jest odnawiany – po 15 minutach trzeba zalogować się
ponownie.

### `POST /api/jwt/login`

```json
{ "login": "jan@example.com", "haslo": "correct-horse-battery" }
```

Wymaga `X-Requested-With: XMLHttpRequest` (bez niego `403 BRAK_UPRAWNIEN`). Walidacja i błędy są takie same jak w
[`POST /api/auth/login`](#post-apiauthlogin), bo endpoint korzysta z tej samej usługi `AuthService.login`:
`400 WALIDACJA`, `401 NIEPRAWIDLOWE_DANE`, `403 KONTO_ZABLOKOWANE`, `429 ZA_DUZO_ZAPYTAN`. Endpoint **nie tworzy sesji
ani cookie**.

- `200`:

```json
{ "accessToken": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.…", "tokenType": "Bearer", "expiresIn": 900,
  "user": { "id": 7, "login": "jan@example.com", "imieNazwisko": "Jan Kowalski", "email": "jan@example.com",
            "telefon": "+48 123 456 789", "rola": "klient", "saldo": 0.0, "zablokowany": false,
            "utworzono": "2026-03-01T12:00:00" } }
```

```bash
curl -s -X POST http://localhost:8080/scootify/api/jwt/login \
  -H 'X-Requested-With: XMLHttpRequest' -H 'Content-Type: application/json' \
  -d '{"login":"jan@example.com","haslo":"correct-horse-battery"}'
```

### `GET /api/jwt/me`

Nagłówek `Authorization: Bearer <accessToken>`. `200` + `User` (świeży z bazy).

- `401 NIEZALOGOWANY` – brak nagłówka `Bearer` (sama sesja tu nie wystarcza) albo konto usunięte po wystawieniu tokenu.
- `401 NIEPRAWIDLOWY_TOKEN` – „Token jest niepoprawny lub wygasł.” – zły podpis, błędny format, zły `iss` lub `aud`,
  wygasły `exp`, inny `alg` niż `HS256`.
- `403 BRAK_UPRAWNIEN` – „Twoje konto zostało zablokowane.” – konto zablokowane po wystawieniu tokenu.
- `500 BLAD_SERWERA` – brak lub niepoprawny `JWT_SECRET_B64`.

```bash
curl -s http://localhost:8080/scootify/api/jwt/me -H "Authorization: Bearer $TOKEN"
```

Zapis hulajnogi tym samym tokenem (serwisant lub administrator; klient dostaje `403`):

```bash
curl -i -X POST http://localhost:8080/scootify/api/hulajnogi \
  -H "Authorization: Bearer $TOKEN" -H 'X-Requested-With: XMLHttpRequest' -H 'Content-Type: application/json' \
  -d '{"kodQr":"HUL-JWT-01","modelId":1,"strefaId":1,"bateria":90,"szerokosc":52.1,"dlugosc":21.0}'
```
