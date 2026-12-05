# 🛴 Scootify – Electric Scooter Fleet Management System

[![CI](https://github.com/ElWalach/Scootify/actions/workflows/ci.yml/badge.svg)](https://github.com/ElWalach/Scootify/actions/workflows/ci.yml)

**Scootify** is a web application designed to manage an electric scooter fleet, handle rentals, and coordinate maintenance operations. The system provides dedicated functionality for customers, administrators, and field operators, covering the entire vehicle lifecycle — from rental and monitoring to repair and relocation.

## 🎯 Project Goal

The goal of this project is to develop a comprehensive system for efficiently managing an electric scooter fleet, monitoring vehicle statuses, and streamlining customer support and field service operations.

## ✨ Features

### 👤 Guest (Unauthenticated User)
- Browse general information about the service and available scooters.
- View an overview map showing scooter locations.
- Access pricing information, terms of service, and FAQs.
- View company contact information.
- Register a new account and log in to the system.

### 🛴 Customer (Authenticated User)
- **Interactive Map** – view scooter locations and availability.
- **Scooter Rentals** – simulate unlocking a scooter and starting a ride.
- **Ride History** – browse previous rentals and completed rides.
- **Digital Wallet** – view the current account balance.
- **Profile Management** – edit personal information.
- **Fault Reporting** – report technical issues, such as a low battery or damaged brakes.

### 🛠️ Administrator
- **Fleet Management** – create, edit, and delete scooter records.
- **Rental Monitoring** – view rental records and current ride statuses.
- **Issue Management** – review and update maintenance reports.
- **Status Management** – monitor scooter availability and technical condition.
- **User Management** – manage accounts, block users, and assign permissions.
- **Maintenance Oversight** – monitor technical issues and maintenance requirements.

### 🔧 Field Operator (Technician)
- **Operational Map** – locate scooters that require intervention.
- **Field Tasks** – access a prioritized list of collection and maintenance tasks.
- **QR Code Scanner** – identify scooters and register service operations.
- **Battery Replacement** – record battery replacement operations.
- **Scooter Collection** – collect


## Running

### Full build – one WAR with the SPA (Tomcat / IntelliJ)

`./mvnw package` builds `target/scootify.war`. Maven also builds the React app in `frontend/` (the plugin downloads
Node 24 and runs `npm ci` + `npm run build` with `VITE_BASE=/scootify/`) and copies the result into the WAR root.
Needs JDK 17+ and internet access on the first run.

Deploy the WAR to Tomcat 11 with context path `/scootify` (IntelliJ: a Tomcat Server run configuration with this
artifact). Then:

- app: <http://localhost:8080/scootify/> (deep links such as `/scootify/app/portfel` work after a refresh)
- API: <http://localhost:8080/scootify/api/health>

Backend only, without Node: `./mvnw package -Pskip-frontend` (or `-DskipFrontend=true`) – the WAR then has no SPA.

### Backend with DevServer + Vite (hot reload for the UI)

```bash
# terminal 1 – API on embedded Tomcat 11 at http://localhost:8080/scootify/api
./mvnw -q -Pskip-frontend test-compile exec:java -Dexec.mainClass=pk.wieik.scootify.DevServer -Dexec.classpathScope=test

# terminal 2 – UI at http://localhost:5173 (proxies /api to :8080/scootify)
cd frontend && npm ci && npm run dev
```

The SQLite file is taken from `-Dscootify.db.path=...`, then env `SCOOTIFY_DB_PATH`, then `~/data/scootify/scootify.db`.
Run all tests with `./mvnw -B verify -Pskip-frontend` (the frontend tests: `cd frontend && npm test -- --run`).

## Simulation

A background job (`SimulationScheduler`) keeps the demo fleet alive while the backend runs. Every tick (15 s by default):

- a reservation that ran out is released (history row, no user);
- a scooter on an active ride (`aktywny`) moves about 60 m in a random direction; a paused ride (`wstrzymany`) stands still;
- every scooter occasionally (1 chance in 500 per tick) goes online or offline.

Battery is not written during a ride. `RideSimulation` drains it from the ride's length when the ride is read and when
it ends, so the drain is applied exactly once. The battery and the `do_naladowania` status change only at ride end.

| Setting | Default | Meaning |
|---------|---------|---------|
| `-Dscootify.simulation=true` or env `SCOOTIFY_SIMULATION=true` | off (`DevServer` turns it on; `-Dscootify.simulation=false` opts out) | start the simulation with the app |
| `-Dscootify.simulation.intervalSeconds=N` | `15` | seconds between ticks, a positive whole number |

## Dev accounts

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
