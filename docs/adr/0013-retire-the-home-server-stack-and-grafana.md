# 0013 — Retire the home-server stack: Grafana, the v1 Postgres, `db/` and `infra/`

- **Status**: Proposed
- **Date**: 2026-12-03
- **Supersedes**: [0003](0003-home-server-docker-compose-postgres-grafana.md)

## Context

[ADR 0008](0008-host-on-railway.md) moved the app to Railway and kept the home stack on
`192.168.1.9` running "until the web dashboard replaces it". That stack is:

- **Grafana** (`infra/grafana/`), with one dashboard over the v1 tables;
- the **v1 Postgres `gravelled`** (`infra/docker-compose.yml`), cycling only;
- **`db/schema.sql` and `db/views.sql`** — the v1 schema and the views Grafana reads.
  Flyway owns the v2 schema since ADR 0005/0006.

The web dashboard ([ADR 0011](0011-web-app.md)) now shows readiness, fitness, the season and the
gates from the v2 data, deployed by [ADR 0012](0012-deploy-one-docker-image-to-railway.md).
Grafana is the only reader of the v1 stack.

## Decision

**Retire the whole home stack. Railway Postgres is the only database.**

1. Delete `infra/` (Docker Compose, Grafana provisioning and dashboard) and `db/` (v1 schema and
   views) from the repo.
2. The backend no longer points at `192.168.1.9`. jOOQ codegen defaults to the Dev Services
   Postgres of a running `./gradlew quarkusDev` (`localhost:5433`, user `quarkus`). The Flyway
   baseline settings, there only to adopt the v1 database, are removed.
3. Stop the containers on `192.168.1.9` once the Railway backfill is done. The v1 data is not
   migrated: everything in it comes back from Garmin (ADR 0006, 0008).

## Alternatives considered

- **Keep Grafana, reading Railway Postgres** (the go-live plan's earlier proposal) — a second
  dashboard to keep in step with the schema, and a database password on the home server.
- **Drop Grafana only, keep the v1 Postgres** — a database nothing reads or writes.

## Consequences

- **Fewer moving parts:** no home server, no second schema, no `gravelled` in the code.
- **Ad-hoc SQL** goes to Railway Postgres (`railway connect Postgres`) — there are no unit
  conversion views any more; the backend converts.
- **Lost:** Grafana's free-form charts. A chart the dashboard lacks is a web feature now.
- `gravelled` stays only in older ADRs, as history.

## Implementation notes

- On the home server: `docker compose down` in the old `infra/` folder. Add `-v` to delete the
  data volumes too — only after the Railway backfill is checked.
- Any old cron job there that ran the v1 ingest goes too.

## Verification

- No file outside `docs/adr/` mentions Grafana, `192.168.1.9`, `db/` or `infra/`.
- `./gradlew build` on the Mac (Dev Services) and `docker build .` still pass.
