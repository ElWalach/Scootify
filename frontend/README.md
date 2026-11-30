# Scootify frontend

React + TypeScript (strict) SPA built with Vite. Conventions: `docs/architecture.md` section 3.

Requires Node >= 22.22 (24 LTS recommended) (`nvm use` reads `.nvmrc`).

## Install

```sh
cd frontend
npm ci
```

## Run against the backend

Start the backend DevServer from the repo root (serves `http://localhost:8080/scootify`):

```sh
./mvnw -q test-compile exec:java -Dexec.mainClass=pk.wieik.scootify.DevServer -Dexec.classpathScope=test
```

Then, in `frontend/`:

```sh
npm run dev
```

Open http://localhost:5173. Vite proxies `/api` to the backend (cookie path `/scootify` is rewritten to `/`).
Point at another backend with `VITE_BACKEND_URL=http://host:port/scootify npm run dev`.

## Checks

```sh
npm run lint
npm run format:check   # npm run format to fix
npm run typecheck
npm test -- --run
npm run build
```

## Testing with MSW

API calls in tests are intercepted by [MSW](https://mswjs.io) (`src/test/server.ts`, started in `src/test/setup.ts`).
Handlers reset after every test and any request without a handler fails the test (`onUnhandledFrame: 'error'`).
Handlers must follow `docs/api.md` exactly (paths under `/api`, Polish field names, error envelope).

Add a handler for one test with `server.use(...)`:

```ts
import { http, HttpResponse } from 'msw'
import { server } from '../test/server'

server.use(
  http.get('/api/scooters', () =>
    HttpResponse.json({ elementy: [], strona: 1, liczba: 20, razem: 0 }),
  ),
  // error case – same envelope as the backend
  http.post('/api/auth/login', () =>
    HttpResponse.json(
      { blad: { kod: 'NIEZALOGOWANY', komunikat: 'Nieprawidłowy login lub hasło.', pola: {} } },
      { status: 401 },
    ),
  ),
)
```

Handlers reused by many tests go into `src/test/handlers.ts` (the default list, empty for now).
Render with `renderWithProviders(<Page />, { route: '/app/portfel' })` (fresh QueryClient without retries + memory
router) or `renderApp('/app/portfel')` to render the real route tree including layouts.
