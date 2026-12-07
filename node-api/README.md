# Scootify – Node.js + Express.js REST API

Osobny, mały serwer REST (projekt 3 z TI2026) obsługujący ten sam zasób co aplikacja Java: `/api/hulajnogi`.
Używa tych samych tabel SQLite (`uzytkownicy`, `modele`, `strefy`, `hulajnogi`) i tego samego formatu haseł,
więc można go uruchomić obok Tomcata na wspólnej bazie.

## Wymagania

- Node.js 24.15 lub nowszy (`node -v`)

## Instalacja i uruchomienie

```bash
cd node-api
npm install
npm run seed        # tworzy schemat i przykładowe dane (modele, strefy, 2 hulajnogi)
SESSION_SECRET=<co najmniej 32 znaki> LAB_ADMIN_LOGIN=admin LAB_ADMIN_PASSWORD=<hasło> npm start
```

API działa pod adresem `http://127.0.0.1:3000/api/hulajnogi` (port zmienisz przez `PORT`).
Testy: `npm test`. Żądania do ręcznego sprawdzenia są w `api-tests.http` (IntelliJ HTTP Client).

## Zmienne środowiskowe

| Zmienna | Wymagana | Opis |
|---|---|---|
| `SESSION_SECRET` | tak | Sekret sesji, co najmniej 32 znaki. Bez niego serwer się nie uruchomi. |
| `LAB_ADMIN_LOGIN` | przy pierwszym starcie | Login konta administratora tworzonego, gdy tabela `uzytkownicy` jest pusta. |
| `LAB_ADMIN_PASSWORD` | przy pierwszym starcie | Hasło tego konta (zapisywane jako hash PBKDF2). |
| `SCOOTIFY_DB_PATH` | nie | Ścieżka do pliku bazy. Musi już istnieć. Domyślnie `node-api/data/scootify.db`. |
| `PORT` | nie | Port HTTP, domyślnie `3000`. |

## Konfiguracja w IntelliJ IDEA

1. Run → Edit Configurations → **+** → *npm*.
2. *Scripts*: `start`, *Working directory*: katalog `node-api`.
3. *Environment variables*: `SESSION_SECRET=...;LAB_ADMIN_LOGIN=admin;LAB_ADMIN_PASSWORD=...`
   (opcjonalnie `SCOOTIFY_DB_PATH=...`).

## Wspólna baza z Tomcatem

Aby oba serwery czytały te same dane, ustaw `SCOOTIFY_DB_PATH` na plik bazy używany przez aplikację Java.
Domyślnie jest to `~/data/scootify/scootify.db`, a na Windows, np.:

```
SCOOTIFY_DB_PATH=C:/Users/<you>/data/scootify/scootify.db
```

Podaj ścieżkę bezwzględną. Plik musi już istnieć (uruchom wcześniej aplikację Java albo `npm run seed` na tej samej bazie).

- **Konta i hasła są wspólne** – użytkownik założony w Javie zaloguje się w Node.js i odwrotnie.
- **Sesje nie są wspólne** – zaloguj się osobno w każdym serwerze (inne ciasteczko `scootify-node.sid`).

## Różnica w kontrakcie

Java API wymaga dodatkowo nagłówka `X-Requested-With: XMLHttpRequest` przy `POST` i `PUT` (ochrona CSRF).
Ten serwer tego nagłówka **nie wymaga** – pozostałe zachowanie (kody, format błędów, pola) jest identyczne.

## Endpointy

| Metoda | Ścieżka | Opis |
|---|---|---|
| GET | `/` | Informacja o aplikacji |
| POST | `/logowanie` | Logowanie (`login`, `haslo`, formularz lub JSON) |
| POST | `/wyloguj` | Wylogowanie |
| GET | `/api/hulajnogi` | Lista hulajnóg (publiczne) |
| GET | `/api/hulajnogi/:id` | Jedna hulajnoga (publiczne) |
| POST | `/api/hulajnogi` | Dodanie hulajnogi (serwisant lub administrator) |
| PUT | `/api/hulajnogi/:id` | Zmiana hulajnogi (serwisant lub administrator) |

Błędy mają format `{ "blad": { "kod", "komunikat", "pola" } }`, tak jak w aplikacji Java.
