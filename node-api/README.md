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
npm run generate-secret   # wypisuje losowy sekret JWT (Base64, 32 bajty) – skopiuj wynik do JWT_SECRET_B64
JWT_SECRET_B64=<wynik z generate-secret> LAB_ADMIN_LOGIN=admin LAB_ADMIN_PASSWORD=<hasło> npm start
```

API działa pod adresem `http://127.0.0.1:3000/api/hulajnogi` (port zmienisz przez `PORT`).
Testy: `npm test`. Żądania do ręcznego sprawdzenia są w `api-tests.http` (IntelliJ HTTP Client).

## Zmienne środowiskowe

| Zmienna | Wymagana | Opis |
|---|---|---|
| `JWT_SECRET_B64` | tak | Klucz HS256 do podpisywania tokenów: 32 losowe bajty zapisane w Base64 (44 znaki, kończą się na `=`). Generujesz go przez `npm run generate-secret`. Bez poprawnego klucza serwer się nie uruchomi. Nie commituj go do Gita. |
| `LAB_ADMIN_LOGIN` | przy pierwszym starcie | Login konta administratora tworzonego, gdy tabela `uzytkownicy` jest pusta. |
| `LAB_ADMIN_PASSWORD` | przy pierwszym starcie | Hasło tego konta (zapisywane jako hash PBKDF2). |
| `SCOOTIFY_DB_PATH` | nie | Ścieżka do pliku bazy. Musi już istnieć. Domyślnie `node-api/data/scootify.db`. |
| `PORT` | nie | Port HTTP, domyślnie `3000`. |

## Konfiguracja w IntelliJ IDEA

1. Run → Edit Configurations → **+** → *npm*.
2. *Scripts*: `start`, *Working directory*: katalog `node-api`.
3. *Environment variables*: `JWT_SECRET_B64=...;LAB_ADMIN_LOGIN=admin;LAB_ADMIN_PASSWORD=...`
   (opcjonalnie `SCOOTIFY_DB_PATH=...`).

## Wspólna baza z Tomcatem

Aby oba serwery czytały te same dane, ustaw `SCOOTIFY_DB_PATH` na plik bazy używany przez aplikację Java.
Domyślnie jest to `~/data/scootify/scootify.db`, a na Windows, np.:

```
SCOOTIFY_DB_PATH=C:/Users/<you>/data/scootify/scootify.db
```

Podaj ścieżkę bezwzględną. Plik musi już istnieć (uruchom wcześniej aplikację Java albo `npm run seed` na tej samej bazie).

- **Konta i hasła są wspólne** – użytkownik założony w Javie zaloguje się w Node.js i odwrotnie.
- **Tokeny nie są wspólne** – token wydany przez Node.js działa tylko w Node.js (inny sekret `JWT_SECRET_B64` niż w Javie). Zaloguj się osobno w każdym serwerze.

## Różnica w kontrakcie

Java API wymaga dodatkowo nagłówka `X-Requested-With: XMLHttpRequest` przy `POST` i `PUT` (ochrona CSRF).
Ten serwer tego nagłówka **nie wymaga** – pozostałe zachowanie (kody, format błędów, pola) jest identyczne.

## Endpointy

| Metoda | Ścieżka | Opis |
|---|---|---|
| GET | `/` | Strona logowania i lista hulajnóg (pliki z `public/`) |
| POST | `/api/auth/login` | Logowanie (JSON `login`, `haslo`); zwraca `accessToken` (JWT) |
| GET | `/api/auth/me` | Dane zalogowanego (wymaga tokenu) |
| GET | `/api/hulajnogi` | Lista hulajnóg (publiczne) |
| GET | `/api/hulajnogi/:id` | Jedna hulajnoga (publiczne) |
| POST | `/api/hulajnogi` | Dodanie hulajnogi (serwisant lub administrator) |
| PUT | `/api/hulajnogi/:id` | Zmiana hulajnogi (serwisant lub administrator) |

## Frontend

Prosta strona w `public/` obsługiwana przez ten sam serwer (ten sam origin, bez CORS). Otwórz `http://localhost:3000/`.

- Logowanie formularzem (login i hasło) – token JWT trafia do pamięci strony.
- Lista hulajnóg z `GET /api/hulajnogi`; przycisk **Edytuj** wypełnia formularz i zmienia go w edycję (`PUT`).
- Dodawanie nowej hulajnogi wymaga zalogowania jako serwisant lub administrator (`POST`).
- **Token jest tylko w pamięci** – nie jest zapisywany w `localStorage` ani `sessionStorage`. Po odświeżeniu strony trzeba zalogować się ponownie.
- **Wyloguj lokalnie** tylko kasuje token w przeglądarce. Token pozostaje ważny do wygaśnięcia (15 minut).

## Logowanie i tokeny JWT

Uwierzytelnianie działa na tokenach JWT (HS256), bez sesji i ciasteczek. Token ważny jest 15 minut (`expiresIn: 900`).

1. `POST /api/auth/login` z `Content-Type: application/json` i body `{ "login": "...", "haslo": "..." }`.
   Odpowiedź `200`: `{ "accessToken": "...", "tokenType": "Bearer", "expiresIn": 900, "user": { "id", "login", "uprawnienia" } }`.
   Odpowiedź ma nagłówek `Cache-Control: no-store`.
2. Każde żądanie chronione wysyłaj z nagłówkiem `Authorization: Bearer <accessToken>`.
3. `GET /api/auth/me` zwraca `{ "id", "login", "uprawnienia" }` dla ważnego tokenu.

Konto (blokada, uprawnienia, usunięcie) sprawdzane jest w bazie przy każdym żądaniu, więc zmiana w bazie działa od razu, bez czekania na wygaśnięcie tokenu.

Przykład w curl:

```bash
TOKEN=$(curl -s -H "Content-Type: application/json" \
  -d '{"login":"admin","haslo":"<hasło>"}' \
  http://127.0.0.1:3000/api/auth/login | node -pe 'JSON.parse(require("fs").readFileSync(0)).accessToken')

curl -s -H "Authorization: Bearer $TOKEN" http://127.0.0.1:3000/api/auth/me
curl -s -X POST -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"kodQr":"NODE-CURL-1","modelId":1,"strefaId":1,"bateria":90,"szerokosc":50.06,"dlugosc":19.94}' \
  http://127.0.0.1:3000/api/hulajnogi
```

Do ręcznych testów w IntelliJ HTTP Client służy `api-tests.http`: zapisuje token w zmiennej `jwt` po logowaniu.
Hasła nie wpisuj do pliku – zamień `WPISZ_HASLO_Z_KONFIGURACJI` lokalnie i nie commituj zmiany.

Błędy mają format `{ "blad": { "kod", "komunikat", "pola" } }`, tak jak w aplikacji Java.
