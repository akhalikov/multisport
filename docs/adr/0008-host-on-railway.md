# 0008 — Host the app on Railway; ingest from the Mac; strip GPS at ingest

- **Status**: Proposed. Superseded in part by
  [0019](0019-sync-garmin-inside-the-app-with-the-personal-api.md) (point 2, ingest on the Mac)
- **Date**: 2026-12-01
- **Supersedes**: [0003](0003-home-server-docker-compose-postgres-grafana.md) for the app. The home
  server keeps running the v1 stack until the web dashboard replaces it (see Consequences).

## Context

The go-live plan ([go-live-plan.md](../go-live-plan.md)) puts the app on a phone. The phone must reach
the backend **outside the home network**, and `192.168.1.9` is LAN-only.

The v2 schema (ADR 0006) exists as Flyway migrations, but nothing fills it: `pipeline/ingest.py`
still writes the v1 tables, cycling only, with no recovery data.

## Decision

1. **Railway, EU region.** One project: the Quarkus backend (which also serves the web app) and a
   Railway Postgres. The repo stays private; Railway deploys it through its GitHub app.
2. **Ingest stays on the Mac** — that is where the Garmin tokens live, and Garmin often blocks logins
   from cloud servers. It writes **straight into Railway Postgres** over Railway's public TCP proxy,
   with TLS (`sslmode=require`) and a strong password. A `POST /api/ingest` endpoint is the safer
   later option; not needed for one user.
3. **Re-backfill, don't migrate.** The home database holds v1 tables. The new database starts empty,
   Flyway creates v2, and ingest v2 fills it from Garmin: **all activity types, all history**, plus
   `daily_recovery` from **2026-07-01**.
4. **GPS coordinates never leave the Mac.** Ingest sets `start/end_lat/lon` to NULL and removes every
   `*Latitude` / `*Longitude` key from `source_raw` before writing. The rule "coordinates live only in
   the LAN database" (CLAUDE.md) becomes "coordinates are not stored".
5. **Login required.** A public URL means auth from day one: one password, a session cookie, the
   secret in Railway's environment (go-live step 5).
6. **Database name: `multisport`** on Railway — the cheapest moment to drop `gravelled` is a new,
   empty database. The home server keeps `gravelled`.

## Alternatives considered

- **Keep the home server, expose it** (port forward or a tunnel) — free, but opens the home network,
  and the phone app depends on the home internet and power.
- **Vercel** — cannot run the Quarkus (JVM) backend and has no own Postgres: three services instead
  of one.
- **Ingest on Railway (cron service)** — no Mac needed, but the Garmin tokens would live in the
  cloud and Garmin may block the logins.
- **`pg_dump` the home database** — it is v1; v2 is "recreate + re-backfill" by design (ADR 0006).

## Consequences

- **Cost:** Railway Hobby, $5/month minimum including $5 of usage; expected ~$5–10/month.
- **The home stack keeps running unchanged** — v1 tables, `db/views.sql`, Grafana and the v1 cron.
  v2 ingest does not touch it. Retire it in its own decision, once the web dashboard covers Grafana.
- **The DSN in `pipeline/.env` now points at Railway.** A wrong `DATABASE_URL` would write v2 rows
  into the v1 home database, which has no v2 tables — the insert fails, so nothing is damaged.
- **Lost for good:** route start/end coordinates in the new database. Routes worth keeping stay as
  GPX files in `routes/`.
- **Health data is in the cloud** (HRV, sleep, resting HR). Accepted for the convenience of a phone
  app; Railway's EU region keeps it in the EU.

## Implementation notes

- `pipeline/ingest.py` (v2): resolves the athlete by Garmin display name and the sport through
  `sport_mappings`; upserts on `(source, source_activity_id)`; HR zones and splits per activity;
  `daily_recovery` from `get_sleep_data` + `get_hrv_data` + `get_stats`, the three raw payloads
  kept in `source_raw`.
- Backend config (`application.properties`, `build.gradle.kts` jOOQ defaults) moves to the Railway
  DSN at deploy time (go-live step 7).

## Verification

- Ingest tests run against a real Postgres 16 with the V1–V5 migrations applied: rows land in v2,
  a second run adds no rows, and no coordinate survives in any column or in `source_raw`.
