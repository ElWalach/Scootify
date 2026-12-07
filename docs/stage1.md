# Stage 1 – server-rendered pages (retired)

Stage 1 of the course project delivered the application as server-rendered HTML from Jakarta Servlets. From stage 2
the UI is the React SPA in `frontend/`, built into the WAR root and served by the same Tomcat (`/scootify/`). The
legacy servlets were removed in issue #49; this file keeps their behaviour for the course report.

The stage-1 accounts, tables and session attributes (`userId`, `login`, `uprawnienia`) are unchanged. The JSON API
(`docs/api.md`) replaces every former page, and its sessions are the same stage-1 sessions.

## Pages and servlets

| Former URL | Servlet | GET | POST |
|---|---|---|---|
| `/logowanie` | `LoginServlet` | Login form (`login`, `haslo`). Shows "Nieprawidłowy login lub hasło." after a failed attempt (`?blad`) and "Konto utworzone. Możesz się zalogować." after registration (`?zarejestrowano`). | Checks the credentials. Success: new session (old one invalidated), attributes `userId`, `login`, `uprawnienia`, inactivity timeout 20 min, redirect to `/hulajnogi`. Failure: redirect to `/logowanie?blad=1`. |
| `/rejestracja` | `RegisterServlet` | Registration form (login up to 64 characters, password min. 12 characters, repeated password). | Creates a **klient** account (`uprawnienia` = 0). Errors are shown on the form: "Hasła nie są takie same.", "Ten login jest już zajęty.", or the validation message. Success: redirect to `/logowanie?zarejestrowano=1`. |
| `/hulajnogi` | `ScootersServlet` | Requires a session, otherwise redirect to `/logowanie`. Shows the logged-in user and role, and a table of all scooters: QR code, model, max speed, zone, battery, status, location; plus a logout button. | – |
| `/wyloguj` | `LogoutServlet` | – | Invalidates the session, redirect to `/logowanie`. |
| `/` | `index.html` (static) | Static start page with links to the three pages above. | – |

All output was HTML-escaped. Roles were shown as `klient`, `serwisant` or `administrator`.

## Where the behaviour lives now

| Former behaviour | Now |
|---|---|
| Login / registration / logout | `POST /api/auth/login`, `POST /api/auth/register`, `POST /api/auth/logout` (`docs/api.md`); the form login `POST /logowanie` (`application/x-www-form-urlencoded`, redirects to `/app` or `/logowanie?blad=1`) exists again, see `docs/api.md` |
| Fleet table | `GET /api/scooters` (public catalogue) and `GET /api/admin/scooters` (staff) |
| Pages | React routes `/logowanie`, `/rejestracja`, `/app/*`, `/admin/*`, `/serwis/*` |
| Serving HTML | `SpaFallbackFilter` forwards browser requests for SPA routes to `index.html` |
