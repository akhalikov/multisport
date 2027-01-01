# Go-live plan — the multisport app

Written **Dec 1, 2026**. Goal: the app live **as soon as possible** — a thin first version,
real Garmin data in, the engine's answers out, on a page you can open on the phone.

Related: [ADR 0007](adr/0007-triathlon-engine-goal-stack.md) (the engine),
[ADR 0009](adr/0009-json-api-for-the-engine.md) (the JSON API),
[ADR 0010](adr/0010-protect-the-api-with-one-password-and-a-session-cookie.md) (the login),
[ADR 0012](adr/0012-deploy-one-docker-image-to-railway.md) (the deploy),
[goals.md](goals.md) (the goal stack the engine plans for).

## What "live" means (v1)

A **private HTTPS URL on Railway**, behind a login, with four screens from real data:

1. **Today** — the readiness call (go / easy / rest) with reasons, and a "legs sore?" toggle
2. **Season** — this week and the weeks ahead from the planner: block, hours per sport, events
3. **Fitness** — CTL / ATL / TSB (fitness / fatigue / form) and the weekly 80/20 split
4. **Gates** — S1–B3 status, a button to confirm a candidate, and this week's "condition" audit

🔧 **Dec 2, 2026: the web app is a desktop dashboard** (ADR 0011). The phone waits for the native SwiftUI app.

🔧 **Jan 1, 2027: the backend syncs Garmin itself** ([ADR 0019](adr/0019-sync-garmin-inside-the-app-with-the-personal-api.md)).
The Python ingest and the Mac job named below are gone.

## The gap that sets the order

⚠️ **`pipeline/ingest.py` still writes the old v1 tables.** It has no `athlete_id`, `sport_id`
or `source_raw`, and it does not fetch recovery data. The v2 schema (V2–V5) exists, but nothing
fills it. **Data is the critical path, not the UI.**

## Steps

| # | Step | Needs | Size | Status |
|---|---|---|---|---|
| **0** | **Land the engine** — `./gradlew test` on the Mac, review, commit, merge `triathlon-engine` | — | 30 min | [x] Dec 1 |
| **1** | **ADR 0008 — hosting** — Railway (EU region): backend + web + Postgres in one place; ingest stays on the Mac; GPS coordinates stripped at ingest; login required. Supersedes ADR 0003 | — | small | [x] |
| **2** | **Ingest v2** — rewrite `ingest.py` for the v2 schema: all sports + `daily_recovery` (HRV, sleep, resting HR). Backfill from Jul 2026 | 0 | **largest** | [x] |
| **3** | **DB additions** — `activities.tss` (computed at ingest or by the backend), `gate_confirmations` table | 0 | small | [x] |
| **4** | **API** — `GET /api/today`, `/api/season`, `/api/fitness`, `/api/gates` + `POST` confirm; jOOQ repositories calling the engine. **Fix the JSON shapes first** | 0, 3 | medium | [x] |
| **5** | **Auth** — one user: password login → session cookie; secret in Railway env. No OAuth yet | 4 | small | [x] |
| **6** | **Web** — React + Vite + TypeScript, the four screens, desktop dashboard (ADR 0011), served by Quarkus | JSON shapes from 4 | medium | [x] |
| **7** | **Deploy** — Dockerfile (JVM first), Railway project + Postgres, env vars, Flyway at start; point ingest at Railway; daily ingest on the Mac (launchd). [ADR 0012](adr/0012-deploy-one-docker-image-to-railway.md) | 2, 4, 5, 6 | medium | 🔧 in review |
| **8** | 🏁 **Live** | 7 | — | [ ] |

**Rough size:** 3–5 focused working sessions, if the Garmin ingest has no surprises. The
wellness endpoints (HRV, sleep) are where surprises usually are.

### Parallel workspaces

After step 0, three agent workspaces can run at once (see `~/work-personal/CLAUDE.md`):

- `ingest-v2` — step 2
- `api` — steps 3–5 (publish the JSON shapes first)
- `web` — step 6, against the published JSON shapes

Step 7 joins them.

## Decisions

### Decided — Dec 3, 2026

- **Grafana and the whole v1 home stack are retired** (ADR 0013): the web dashboard replaces the
  charts, and Railway is the only database.

### Decided in ADR 0008 — Dec 1, 2026

- **Ingest writes straight into Railway Postgres** over its public TCP address, with TLS and a
  strong password. A `POST /api/ingest` endpoint is the safer later option.
- **Re-backfill from Garmin**, no `pg_dump` of the v1 home database.
- **The Railway database is `multisport`.** The home server's `gravelled` is retired with the
  rest of the v1 stack (ADR 0013).

### Decided — Dec 1, 2026

- **Hosting: Railway**, not Vercel. Vercel cannot run the Quarkus (JVM) backend and has no own
  Postgres, so it would mean three services instead of one.
- **Backend stays Kotlin / Quarkus.** Node or Python would save $0–2 a month at most (Railway
  Hobby is a $5 minimum that includes $5 of usage). To cut cost later: **Quarkus native image**
  (~40–70 MB RAM instead of ~250–400 MB) and **Railway service sleeping**.
- ~~**The repo stays private.**~~ **Changed Dec 3, 2026** ([ADR 0014](adr/0014-split-the-code-into-a-public-repo.md)):
  the code moves to a public repo with fresh history; the knowledge base (health data, body
  measurements, routes) stays in `multisport-private`. Railway deploys from the public repo.

## Cost

Railway **Hobby: $5/month, includes $5 of usage**. Over that: $10 per GB RAM, $20 per vCPU,
$0.15 per GB storage, per month ([pricing](https://docs.railway.com/pricing/plans), checked
Dec 1, 2026). Expected **~$5–10/month** for a JVM backend + small Postgres — an estimate, not a
measurement.

## After live

- [ ] Quarkus native image (cost). Service sleeping would stop the Garmin sync (ADR 0019)
- [ ] Nightly `pg_dump` backup (check what Railway offers for volume backups first)
- [ ] Stop the v1 stack on 192.168.1.9 (`docker compose down`), once Railway has the backfill
- [ ] SwiftUI iPhone app on the same API
- [ ] Claude-written plans, checked by the same validators (ADR 0007)

## Setup notes

- Railway CLI: `brew install railway` (or `npm install -g @railway/cli`), then `railway login`.
  Link the project at deploy time with `railway init` / `railway link`.
