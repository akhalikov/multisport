# Multisport

A personal training engine for one athlete working through a goal stack: a long gravel time
attempt, a sprint triathlon, then an IRONMAN 70.3. It reads Garmin data and answers the questions
of the morning and the season:

- **Today** — go, easy or rest, with the reasons (training load, HRV, sleep, a "legs sore?" check)
- **Fitness** — fitness, fatigue and form (CTL / ATL / TSB) and the weekly easy-vs-hard split
- **Season** — the planned weeks: block, hours per sport, events
- **Gates** — a ladder of benchmarks to the 70.3, with a go / no-go date

## How it fits together

```
Garmin ──▶ pipeline/ (Python, runs on a Mac) ──▶ Postgres ◀── backend/ (Kotlin + Quarkus) ◀── web/ (React)
                                                                  └─ engine: pure Kotlin
```

| Folder | What | Read first |
|---|---|---|
| `backend/` | Kotlin + Quarkus + jOOQ + Flyway. Hexagonal: `engine` (domain, pure Kotlin), `application` (Actions / Queries), `infrastructure` (REST in, jOOQ out) | [backend/README.md](backend/README.md), [backend/CLAUDE.md](backend/CLAUDE.md) |
| `web/` | A desktop dashboard, React + Vite + TypeScript, hand-drawn SVG charts | [web/README.md](web/README.md) |
| `pipeline/` | Garmin → Postgres ingest: every activity type plus daily recovery. GPS is never stored | [pipeline/README.md](pipeline/README.md) |
| `docs/adr/` | Architecture Decision Records — the why behind each choice | [docs/adr/README.md](docs/adr/README.md) |

One Docker image serves the dashboard and the API from one origin, on Railway
([ADR 0012](docs/adr/0012-deploy-one-docker-image-to-railway.md)). The plan to go live is in
[docs/go-live-plan.md](docs/go-live-plan.md).

## Run it locally

Needs JDK 21, Node 22 and Docker.

```bash
cd backend && ./gradlew quarkusDev     # API on :8080; Dev Services starts Postgres; needs the login settings in backend/.env (backend/README.md)
cd web && npm install && npm run dev   # dashboard on :5173, proxies /api to :8080
```

`./gradlew build` generates the jOOQ classes against a throwaway Postgres (Docker) and runs all tests.

## Personal data

The code holds no personal data: no athlete row, no thresholds, no readings. The athlete row is
inserted by hand into each database ([ADR 0014](docs/adr/0014-split-the-code-into-a-public-repo.md)).
The training notes and health records live in a separate private repo.

## Licence

[MIT](LICENSE)
