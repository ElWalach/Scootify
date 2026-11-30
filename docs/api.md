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

<!-- Filled by #18. Replace this comment with the section; keep other sections untouched. -->

_Not implemented yet._

## Scooter catalog – `/api/scooters`

<!-- #12 (catalog read endpoints) is documented below; #20 appends reserve/rent below this line. -->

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
reservation. `serwisant` and `administrator` see everything.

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
curl -i -c jar -X POST http://localhost:8080/scootify/api/contact \
  -H 'Content-Type: application/json' -H 'X-Requested-With: XMLHttpRequest' \
  -d '{"imie":"Anna","email":"anna@example.com","wiadomosc":"Dzień dobry, mam pytanie."}'
```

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
