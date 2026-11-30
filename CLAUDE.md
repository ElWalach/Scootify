# Scootify – agent guide

Electric-scooter fleet app (university project, team 13). Backend: Java 17 + Jakarta Servlets + JDBC + SQLite
(Tomcat 11, context `/scootify`). Frontend: React SPA in `frontend/`.

**Read before coding:** `docs/architecture.md` (binding conventions), `docs/api.md` (REST contract),
`docs/design/tokens.md` + `docs/design/screens/*.md` (Figma layer outlines with exact copy).
Screen PNGs are **not in git** (kept local): view them at
`/Users/dbrach/dev/GitHub/Scootify/docs/design/screens/<screen>.png` (absolute path – works from any worktree). The GitHub issue you work on is the spec.

Rules:
- Work only on your issue's scope; one issue = one branch `<issue>-<slug>` = one PR with `Closes #<issue>`.
- Backend: no Spring/ORM/JSP; PreparedStatement only; schema changes only via new migrations; update `docs/api.md`
  for any endpoint change.
- Frontend: Tailwind tokens only (no raw hex), Polish UI copy, TanStack Query for server state, MSW in tests.
- Add tests with every change. Before pushing run:
  - backend: `./mvnw -B verify` (if `mvnw` is not there yet: `mvn -B verify`)
  - frontend: `cd frontend && npm run lint && npm run typecheck && npm test -- --run && npm run build`
- Never commit `context/`, `.DS_Store`, `*.db`, `node_modules/`, `dist/`, `target/`.
- If local Java isn't on PATH: `export JAVA_HOME=/opt/homebrew/opt/openjdk PATH=/opt/homebrew/opt/openjdk/bin:$PATH`.
