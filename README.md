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


## Running locally without IntelliJ

Needs only a JDK 17+. Starts the backend on embedded Tomcat 11 at <http://localhost:8080/scootify/logowanie>:

```bash
./mvnw -q test-compile exec:java -Dexec.mainClass=pk.wieik.scootify.DevServer -Dexec.classpathScope=test
```

The SQLite file is taken from `-Dscootify.db.path=...`, then env `SCOOTIFY_DB_PATH`, then `~/data/scootify/scootify.db`.
Run all tests with `./mvnw -B verify`.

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
