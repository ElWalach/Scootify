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
