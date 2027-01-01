# web — the multisport app (React + Vite + TypeScript)

A desktop dashboard over the JSON API (ADR 0009), behind the login with Strava (ADR 0017): **Today** (the
readiness call), **Fitness**, **Season**, **Easy vs hard by week** and **Gates**, on one page. The
phone waits for the native app.
Design and choices: [ADR 0011](../docs/adr/0011-web-app.md).

## Run

```bash
cd web
npm install
npm run dev        # http://localhost:5173 — proxies /api to Quarkus on :8080 (./gradlew quarkusDev)
npm test           # vitest: API client, every section, the dashboard, login
npm run build      # type-check + production build into dist/
```

Log in with Strava. This needs the real Strava values in `backend/.env` (see
[backend/README.md](../backend/README.md)). The session cookie is `Secure`: Chrome and Firefox
accept it on `http://localhost`; Safari may not — use Chrome for local development.

## Layout

- `src/api.ts` — the API types (copied from ADR 0009 / 0017) and one `request` function
- `src/App.tsx` — the dashboard grid and the login switch (`LogoutButton.tsx` ends the session)
- `src/ThemeButton.tsx` — light or dark mode, kept in the browser; without a choice the page follows the system
- `src/panels/` — one file per section (fitness charts and weekly intensity share one load)
- `src/LineChart.tsx` — the fitness and form charts (SVG, crosshair tooltip, arrow keys)
- `src/test/` — tests and fixtures. `fixtures/season.json` is real engine output; the others follow
  the ADR 0009 examples
