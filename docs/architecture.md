# Scootify – architecture & conventions

This is the contract every change (human or agent) follows. If a PR needs to break a rule here, update this file in
the same PR and say why in the description.

## 1. Big picture

```
 React SPA (frontend/, Vite)  ──fetch /api/* (JSON, session cookie)──▶  Jakarta Servlets (Tomcat 11, /scootify)
  (WAR root, served under                                                ├─ api/      REST servlets (HTTP only)
   /scootify/; SpaFallbackFilter)                                        ├─ service/  business rules, transactions
                                                                         ├─ repository/ SQL (PreparedStatement)
                                                                         └─ db/       Database (JDBC → SQLite file)
```

- **Backend** stays on the course stack: Java 17, Jakarta Servlet 6 (Tomcat 11), plain JDBC + `sqlite-jdbc`,
  no Spring, no ORM, no JSP for new features. Layering from stage 1 is kept: *servlet → repository → JDBC*,
  with a `service` layer added for business rules that span repositories or need a transaction.
- **Frontend** is a separate SPA in `frontend/`. In development Vite proxies `/api` to Tomcat
  (`http://localhost:8080/scootify`). The Maven build (`frontend-maven-plugin`) builds the SPA with `VITE_BASE=/scootify/`
  and copies it into the WAR root; `web/SpaFallbackFilter` serves `index.html` for client-side routes. `-Pskip-frontend`
  builds the backend alone.
- The REST API is also a deliverable on its own (course requirement §6): public, documented in `docs/api.md`.
- The stage-1 server-rendered servlets were retired in #49; their behaviour is recorded in `docs/stage1.md`.
  Do not add HTML servlets.

### Runtime diagram

Requests flow top to bottom through one layer each; the servlets never touch JDBC directly. The two filters
run before every `/api/*` servlet (`ApiSecurityFilter`) or for every page request (`SpaFallbackFilter`).

```mermaid
flowchart TB
  SPA["Browser: React SPA<br/>(frontend/, Vite build)"]
  subgraph Tomcat["Tomcat 11 · context /scootify · scootify.war"]
    direction TB
    SPAF["SpaFallbackFilter (/*)<br/>static files, SPA routes → index.html"]
    SEC["ApiSecurityFilter (/api/*)<br/>CSRF header · role guard · blocked users"]
    API["api/ servlets<br/>HTTP + JSON only (Gson, Json helper)"]
    SVC["service/<br/>business rules, transactions"]
    REPO["repository/<br/>PreparedStatement SQL"]
    DB["db/ Database + Migrations<br/>JDBC, sqlite-jdbc"]
    LIS["web/AppListener (startup)<br/>migrations · dev seed · simulation"]
  end
  SQLITE[("SQLite file<br/>scootify.db")]
  UPLOADS[("uploads/<br/>photos, next to the DB file")]

  SPA -- "GET /scootify/… (HTML, JS, CSS)" --> SPAF
  SPA -- "fetch /scootify/api/* (JSON, JSESSIONID)" --> SEC
  SEC --> API --> SVC --> REPO --> DB --> SQLITE
  SVC -- "UploadStore" --> UPLOADS
  LIS -. at context startup .-> DB
```

### Packaging and dev setup

`./mvnw package` produces one WAR: the `frontend` profile (active by default) builds the SPA with Node 24 and
copies `frontend/dist` into the WAR root, next to the servlet classes. `-Pskip-frontend` drops the SPA and Node.
In development the backend runs without a WAR (`DevServer`, test scope) and Vite serves the UI on its own port.

```mermaid
flowchart LR
  FE["frontend/ src<br/>React + Vite"] -- "frontend-maven-plugin<br/>Node 24 · npm ci · vite build<br/>VITE_BASE=/scootify/" --> DIST["frontend/dist"]
  JAVA["src/main/java<br/>servlets · services · repositories"] -- "javac --release 17" --> WAR
  DIST -- "maven-war-plugin<br/>copied into WAR root" --> WAR[("target/scootify.war")]
  WAR -- "deploy as /scootify" --> TOMCAT["Tomcat 11<br/>(IntelliJ run configuration or standalone)"]

  DEVS["DevServer (test scope)<br/>embedded Tomcat :8080/scootify"]
  VITE["Vite dev server :5173<br/>proxies /api to :8080/scootify"]
  VITE -- "/api" --> DEVS
```

## 2. Backend conventions

**Packages** (`pk.wieik.scootify`): `db`, `auth`, `repository`, `service`, `api` (REST servlets + filters + JSON
helpers), `web` (startup listener, SPA fallback filter), `model` (shared records/enums if needed).

**Database**
- File path resolution: system property `scootify.db.path` → env `SCOOTIFY_DB_PATH` → default
  `~/data/scootify/scootify.db`. Tests always use a temp file.
- Schema changes only via numbered migrations in `db/Migrations` (table `schema_version`). Never edit an applied
  migration; add a new one. SQLite can't alter CHECK constraints → rebuild table inside the migration.
- Table/column names stay **Polish snake_case** like stage 1 (`hulajnogi`, `przejazdy`, `kod_qr`, …).
- Scooter statuses: `dostepna`, `zarezerwowana`, `w_uzyciu`, `do_naladowania`, `w_serwisie`.
- Roles (`uzytkownicy.uprawnienia`): `0` klient, `1` serwisant, `2` administrator. JSON exposes them as strings
  `"klient" | "serwisant" | "administrator"`.
- Money: stored as `REAL` (PLN), computed with `BigDecimal`, rounded `HALF_UP` to 2 dp. Times: `TEXT` in
  `yyyy-MM-dd'T'HH:mm:ss` (local time, Europe/Warsaw); JSON uses the same ISO string.
- Every multi-step write (rent, end ride, top-up, status change + history) runs in one JDBC transaction
  (`setAutoCommit(false)`), and "check then update" uses a conditional `UPDATE … WHERE status = ?` + row-count check
  so two clients can't rent the same scooter.
- Always `PreparedStatement`; never concatenate user input into SQL (sort columns come from a whitelist).

**REST API**
- Base path `/api`. Resource names in English as in the brief (`/api/scooters`, `/api/reports`, …); JSON field
  names and query params in **Polish camelCase** matching the domain (`kodQr`, `bateria`, `strefa`, `bateriaOd`,
  `strona`, `liczba`).
- JSON via **Gson** (`api/Json` helper). Request/response bodies are Java `record`s.
- Pagination: `?strona=1&liczba=20` (1-based, `liczba` max 100, default 20). Paged response:
  `{"elementy": [...], "strona": 1, "liczba": 20, "razem": 57}`.
- Errors: proper status code + body `{"blad": {"kod": "WALIDACJA", "komunikat": "…", "pola": {"email": "…"}}}`.
  Codes: `WALIDACJA` 400, `NIEZALOGOWANY` 401, `BRAK_UPRAWNIEN` 403, `NIE_ZNALEZIONO` 404, `KONFLIKT` 409,
  `BLAD_SERWERA` 500 (never leak stack traces). Messages are user-facing Polish.
- Methods: GET read, POST create/action (`/api/scooters/{id}/rent`), PUT full update, PATCH partial, DELETE.
  201 + body on create, 204 on empty success.
- Auth: `HttpSession` (cookie `JSESSIONID`, HttpOnly, SameSite=Lax). Session attributes `userId`, `login`,
  `uprawnienia` (same as stage 1). Session id rotated on login.
- CSRF: every non-GET `/api/*` request must send `X-Requested-With: XMLHttpRequest`; `ApiSecurityFilter` returns 403
  otherwise. Bodies must be `application/json` (except file uploads: `multipart/form-data`).
- Authorization is checked twice: `ApiSecurityFilter` by path prefix (`/api/me/**`, `/api/rides/**` → any logged-in
  user; `/api/service/**` → serwisant or administrator; `/api/admin/**` → administrator) **and** in the service
  method. Blocked users get 403 on everything except logout.
- Every new/changed endpoint is documented in `docs/api.md` in the same PR (params, example request/response,
  status codes).

**Tests** (JUnit 5, `mvn verify` must pass)
- Unit tests for pure logic (pricing, status transitions, validation).
- Repository/service tests against a temp SQLite file (`TestDatabase` helper).
- API tests start embedded Tomcat via `TestServer` and call it with `java.net.http.HttpClient`. Name them `*IT`
  (run by Failsafe in `verify`); plain `*Test` classes run in Surefire. Order: `TestDatabase.create()` **before**
  `TestServer.start()` (AppListener must see the temp DB). One DB + server per test class; tests must not depend
  on each other's rows. Keep PBKDF2 hashing in tests minimal (~0.3 s each).
- `DevServer` (test scope) runs the backend on `:8080/scootify` without IntelliJ:
  `./mvnw -q -Pskip-frontend test-compile exec:java -Dexec.mainClass=pk.wieik.scootify.DevServer -Dexec.classpathScope=test`.

## 3. Frontend conventions

Stack: Vite · React · TypeScript (strict) · React Router · TanStack Query · Tailwind CSS · react-hook-form + zod ·
Leaflet + react-leaflet (OpenStreetMap tiles, no API keys) · lucide-react icons · Vitest + Testing Library + MSW ·
ESLint + Prettier. Versions pinned by `package-lock.json`.

```
frontend/src/
  api/          client.ts (fetch wrapper, CSRF header, ApiError), types.ts (DTOs mirroring docs/api.md),
                one file of query/mutation hooks per domain (scooters.ts, auth.ts, rides.ts, …)
  components/ui/   design-system primitives (Button, Field, Badge, StatusBadge, Card, Chip, Logo, …)
  components/map/  ScooterMap, pins, zone layers (shared by all roles)
  features/<area>/ guest, auth, client, admin, service – pages + feature-local components
  layouts/      PublicLayout, ClientLayout, ServiceLayout, AdminLayout
  lib/          format.ts (pl-PL money/distance/time), constants
  test/         setup.ts, msw handlers, render helpers
  routes.tsx
```

- **Routes**: one line per screen in `src/routes.tsx` (`[path, title, element?]`); a feature PR wires its page by
  adding the element to its own line only, as `page(() => import('./features/<area>/<Page>'))` (default export) so
  no import line is needed. Route list (from the spec): public `/`, `/cennik`, `/mapa`, `/pomoc`, `/logowanie`, `/rejestracja`;
  client `/app/*`; service `/serwis/*`; admin `/admin/*`. Guards redirect by role (`RequireRole`).
- UI copy is **Polish**, addressing the user with "Ty"; code, comments and commits in English.
- URLs returned by the API (`/api/...`) must go through `resolveApiUrl` (`api/client.ts`) before rendering.
- Styling only through Tailwind tokens from `docs/design/tokens.md` – no raw hex in components.
- Server state lives in TanStack Query; no global store unless a PR justifies it. Polling (map) ≤ every 5 s.
- Each screen matches its Figma reference in `docs/design/screens/` (PNG and/or layer outline `.md`).
- Accessibility: labelled inputs, keyboard-operable controls, WCAG AA contrast, `aria-live` for async results.
- Tests: every page/feature gets RTL tests with MSW mocks covering happy path + one error/empty state.
  `npm run lint && npm run typecheck && npm test -- --run && npm run build` must pass.

## 4. Workflow

- One GitHub issue → one branch → one PR. Branch `<issue>-<slug>` (e.g. `12-guest-home-page`).
- Conventional commits: `feat(api): …`, `fix(frontend): …`, `test: …`, `ci: …`, `docs: …`.
- PR description: short summary, bullet list of changes, how to test, screenshots for UI, and `Closes #<issue>`.
- CI (`.github/workflows/ci.yml`) must be green before merge; squash-merge; delete branch.
- Keep PRs reviewable (roughly < 600 changed lines excluding lockfiles/generated). Split if bigger.
