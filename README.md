# 🛴 Scootify – Electric Scooter Fleet Management System

[![CI](https://github.com/ElWalach/Scootify/actions/workflows/ci.yml/badge.svg)](https://github.com/ElWalach/Scootify/actions/workflows/ci.yml)

**Scootify** is a web application designed to manage an electric scooter fleet, handle rentals, and coordinate maintenance operations. The system provides dedicated functionality for customers, administrators, and field operators, covering the entire vehicle lifecycle — from rental and monitoring to repair and relocation.

## 🎯 Project Goal

The goal of this project is to develop a comprehensive system for efficiently managing an electric scooter fleet, monitoring vehicle statuses, and streamlining customer support and field service operations.

## ✨ Features

The React app (`frontend/`) shows each role its own area. Paths are relative to the site root, e.g. `/app` in the
customer area.

### 👤 Guest (not logged in)

- **Home and pricing** – service overview (`/`) and the price list (`/cennik`).
- **Overview map** – scooter locations without an account (`/mapa`).
- **Help** – FAQ, terms of service and a contact form (`/pomoc`).
- **Account** – register (`/rejestracja`) and log in (`/logowanie`).

### 🛴 Customer (`klient`, area `/app`)

- **Map** – nearby scooters with their availability and details; a scooter can be reserved for 10 minutes.
- **Unlock and ride** – unlock by QR code or from the map, then pause, resume or end the active ride (`/app/przejazd`) and see the summary.
- **Ride history** – previous rides (`/app/przejazdy`).
- **Digital wallet** – balance, top-ups and time packages (`/app/portfel`).
- **Profile** – edit personal data and change the password (`/app/profil`).
- **Fault reporting** – report a technical issue, such as a low battery or damaged brakes, optionally with a photo, and follow its status (`/app/zglos-usterke`, `/app/zgloszenia`).

### 🔧 Field operator (`serwisant`, area `/serwis`)

Administrators can open this area too.

- **Operational map** – locate scooters that require intervention (`/serwis`).
- **Field tasks** – prioritised list of collection and maintenance tasks; start and complete them (`/serwis/zadania`).
- **QR code scanner** – identify a scooter by its code and run quick actions: battery replacement and pick-up to the van (`/serwis/skanuj`).
- **Repairs** – diagnostics and repair of reported faults (`/serwis/naprawy`).
- **Relocation** – collect vehicles and deliver them to a target zone, with a control photo and checklist (`/serwis/relokacja/:id`).

### 🛠️ Administrator (`administrator`, area `/admin`)

- **Dashboard** – fleet and rental overview (`/admin`).
- **Fleet management** – create, edit and delete scooters, change their status and review the status history (`/admin/flota`).
- **Rental monitoring** – rental records and current ride statuses, with CSV export (`/admin/wypozyczenia`).
- **Fault reports** – review reports, assign them to service staff, set priority and status (`/admin/zgloszenia`).
- **User management** – search accounts, create, edit and block users, and assign roles (`/admin/uzytkownicy`).
- **Pricing and zones** – price list and zone areas on the map (`/admin/cennik`).
- **Settings** – account and session settings (`/admin/ustawienia`).

## 🧰 Tech stack

| Part | Technologies |
|------|--------------|
| Backend | Java 17, Jakarta Servlets 6 on Tomcat 11 (embedded Tomcat for tests and `DevServer`), plain JDBC with SQLite (`sqlite-jdbc`), Gson, JUnit 5, Maven (`./mvnw`) |
| Frontend | React, TypeScript (strict), Vite, React Router, TanStack Query, Tailwind CSS, react-hook-form + zod, Leaflet with OpenStreetMap tiles (no API keys), lucide-react icons |
| Quality | Vitest, Testing Library, MSW (API mocks), ESLint, Prettier, Maven Failsafe (`*IT` API tests), GitHub Actions CI |

The backend deliberately uses no Spring, ORM or JSP. Conventions for both halves are in
[`docs/architecture.md`](docs/architecture.md).

## 🚀 Running

### Prerequisites

- **JDK 17+** (CI builds with Temurin 17). The Maven wrapper `./mvnw` is included; no Maven install is needed.
- **Node.js 22.22+** for the frontend. Node 24 LTS is recommended (`frontend/.nvmrc`; `nvm use` reads it).
- Internet access on the first run: Maven and npm download their dependencies, and the full WAR build downloads Node.

### Option A – backend with DevServer and Vite (hot reload for the UI)

Use two terminals from the repository root:

```bash
# terminal 1 – API on embedded Tomcat 11 at http://localhost:8080/scootify/api
./mvnw -q -Pskip-frontend test-compile exec:java -Dexec.mainClass=pk.wieik.scootify.DevServer -Dexec.classpathScope=test

# terminal 2 – UI at http://localhost:5173 (proxies /api to :8080/scootify)
cd frontend && npm ci && npm run dev
```

Open <http://localhost:5173> and log in with one of the [dev accounts](#-dev-accounts). `DevServer` fills an empty
database with demo data and starts the [fleet simulation](#-simulation). Point the UI at another backend with
`VITE_BACKEND_URL=http://host:port/scootify npm run dev`.

### Option B – one WAR with the SPA (Tomcat / IntelliJ)

`./mvnw package` builds `target/scootify.war`. Maven also builds the React app in `frontend/` (the plugin downloads
Node 24 and runs `npm ci` + `npm run build` with `VITE_BASE=/scootify/`) and copies the result into the WAR root.

Deploy the WAR to Tomcat 11 with context path `/scootify` (IntelliJ: a Tomcat Server run configuration with this
artifact). Then:

- app: <http://localhost:8080/scootify/> (deep links such as `/scootify/app/portfel` work after a refresh)
- API: <http://localhost:8080/scootify/api/health>

Backend only, without Node: `./mvnw package -Pskip-frontend` (or `-DskipFrontend=true`) – the WAR then has no SPA.

### Configuration

| Setting | Default | Meaning |
|---------|---------|---------|
| `-Dscootify.db.path=…` or env `SCOOTIFY_DB_PATH` | `~/data/scootify/scootify.db` | SQLite file (created and migrated on start-up). Uploaded photos go to `uploads/` next to it |
| `-Dscootify.seed=true` or env `SCOOTIFY_SEED=true` | off (`DevServer` turns it on; `-Dscootify.seed=false` opts out) | load the demo data into an **empty** database – see [Dev accounts](#-dev-accounts) |
| `ADMIN_LOGIN` + `ADMIN_PASSWORD` (env, set both or neither) | – | when the database has no users, create the first administrator account at start-up |
| `-Dscootify.simulation=true` or env `SCOOTIFY_SIMULATION=true` | off (`DevServer` turns it on; `-Dscootify.simulation=false` opts out) | start the fleet simulation with the app |
| `-Dscootify.simulation.intervalSeconds=N` | `15` | seconds between simulation ticks, a positive whole number |
| `VITE_BACKEND_URL` (frontend, dev) | `http://localhost:8080/scootify` | backend that Vite proxies `/api` to |

Alternatywne API REST w Node.js + Express (ten sam zasób `/api/hulajnogi`, wspólna baza): [`node-api/README.md`](node-api/README.md).

## 🧪 Tests

```bash
# backend: unit tests (Surefire) and API integration tests on embedded Tomcat (Failsafe)
./mvnw -B verify -Pskip-frontend

# frontend: Vitest + Testing Library, API mocked with MSW
cd frontend && npm test -- --run
```

CI runs these checks on every pull request. The frontend job runs all of the following, in this order:

```bash
cd frontend
npm run lint
npm run format:check   # npm run format to fix
npm run typecheck
npm test -- --run
npm run build
```

`*Test` classes are plain unit tests; `*IT` classes start Tomcat through `TestServer` and call the REST API with
`java.net.http.HttpClient`. Both use a temporary SQLite file (`TestDatabase`), never the development database.

### End-to-end tests (Playwright, chromium)

```bash
cd frontend && npx playwright install chromium   # once
npm run e2e
```

Playwright starts the backend (`DevServer`, temp SQLite file seeded with the dev data, simulation off) on port 8080
and the Vite dev server on 5173, then runs `frontend/e2e/*.spec.ts`. Port 8080 must be free; to use another one set
`BACKEND_PORT=8081 npm run e2e`. Report and traces: `frontend/playwright-report/`, `frontend/test-results/`.
In CI this is the `e2e` job.

## 👤 Dev accounts

`DevServer` fills an **empty** database with demo data (50 scooters in Kraków, zones, pricing, ride history, fault
reports, service tasks). Opt out with `-Dscootify.seed=false`; with Tomcat outside `DevServer` set `SCOOTIFY_SEED=true`
(or `-Dscootify.seed=true`). Seeding is skipped when the `hulajnogi` table already has rows; delete the SQLite file to
start over. Never enable it in production – the password is public.

All accounts use the password `Scootify2026!`:

| Login         | Role          | Notes                       |
|---------------|---------------|-----------------------------|
| `admin`       | administrator | Anna Nowak                  |
| `serwis`      | serwisant     | Piotr Wiśniewski            |
| `JanKowalski` | klient        | wallet 50,00 zł, ride history |
| `AnnaNowak`   | klient        | wallet 12,50 zł, ride history |
| `zablokowany` | klient        | blocked account             |

## 🔄 Simulation

A background job (`SimulationScheduler`) keeps the demo fleet alive while the backend runs. Every tick (15 s by default):

- a reservation that ran out is released (history row, no user);
- a scooter on an active ride (`aktywny`) moves about 60 m in a random direction; a paused ride (`wstrzymany`) stands still;
- every scooter occasionally (1 chance in 500 per tick) goes online or offline.

Battery is not written during a ride. `RideSimulation` drains it from the ride's length when the ride is read and when
it ends, so the drain is applied exactly once. The battery and the `do_naladowania` status change only at ride end.

The settings are in the [configuration table](#configuration).

## 🗂️ Project structure

```
Scootify/
├── src/main/java/pk/wieik/scootify/
│   ├── api/           REST servlets, ApiSecurityFilter, JSON helpers (HTTP only)
│   ├── service/       business rules, transactions, simulation
│   ├── repository/    SQL with PreparedStatement
│   ├── db/            Database, numbered migrations (V1…), DevSeeder
│   ├── auth/          password hashing
│   ├── model/         shared records and helpers
│   └── web/           AppListener (start-up), SpaFallbackFilter
├── src/test/java/     unit tests, *IT API tests, DevServer, TestServer / TestDatabase helpers
├── frontend/          React SPA (Vite): src/api, src/features/{guest,auth,client,service,admin}, src/layouts, src/routes.tsx
├── docs/              architecture, REST API, stage-1 notes, design references
├── sql/               sample data script (dane-testowe.sql)
├── .github/           CI workflow and pull request template
├── pom.xml            Maven build: WAR packaging, frontend profile, skip-frontend profile
└── mvnw               Maven wrapper
```

## 📚 Documentation

- [`docs/architecture.md`](docs/architecture.md) – layers, conventions and diagrams (runtime and build).
- [`docs/api.md`](docs/api.md) – REST API contract: every endpoint with parameters, examples and status codes.
- [`docs/stage1.md`](docs/stage1.md) – the retired stage-1 server-rendered pages and their behaviour.
- [`docs/design/`](docs/design/README.md) – design tokens ([`tokens.md`](docs/design/tokens.md)) and one outline per
  screen in [`docs/design/screens/`](docs/design/screens/). The PNG screenshots are not in git.
- [`CLAUDE.md`](CLAUDE.md) – guide for contributors and coding agents.
