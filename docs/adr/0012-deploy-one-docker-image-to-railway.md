# 0012 — Deploy one Docker image to Railway, built with a throwaway Postgres for jOOQ

- **Status**: Proposed. Superseded in part by
  [0019](0019-sync-garmin-inside-the-app-with-the-personal-api.md) (point 7, the daily sync with launchd)
- **Date**: 2026-12-03

## Context

Go-live step 7 ([go-live-plan.md](../go-live-plan.md)) puts the app on Railway, as
[ADR 0008](0008-host-on-railway.md) decided. Three things shape the build:

- **jOOQ codegen reads a live, migrated database.** The generated classes are not committed
  (`build/generated-sources/jooq`), and a Railway build has no database to read.
- **The web app and the API must share one origin.** The session cookie is `SameSite=Strict`
  ([ADR 0010](0010-protect-the-api-with-one-password-and-a-session-cookie.md)), and the web app
  calls `/api` on its own host ([ADR 0011](0011-web-app.md)).
- **Ingest runs on the Mac** (ADR 0008), so a daily sync must run there without a person.

## Decision

**One Docker image, built by Railway from the repo root on every push to `main`.**

1. **Three stages** in `Dockerfile`:
   - `web` — `npm ci` and `npm run build` in `web/`;
   - `backend` — copies `web/dist` into `src/main/resources/META-INF/resources`, so Quarkus serves
     the dashboard at `/`, then runs `backend/docker/build.sh`;
   - run — a JRE image with `build/quarkus-app` only, as a non-root user.
2. **jOOQ codegen through `dev.monosoul.jooq-docker`.** Its `generateJooqClasses` task runs the
   Flyway migrations on a throwaway Postgres 16 and generates the classes; `compileKotlin` depends
   on it, so `./gradlew build` works on a fresh checkout. On the Mac it starts the database with
   Testcontainers (Docker). The Railway build has no Docker, so **`backend/docker/build.sh`** starts
   Postgres 16 inside the build container and sets `JOOQ_DB_HOST`; the plugin then uses that
   database. It dies with the build stage.
3. **Railway config in `railway.json`:** Dockerfile builder; a deploy only when `backend/`, `web/`,
   `Dockerfile` or `railway.json` change (not for docs or the pipeline); health check
   `/q/health/ready` (it includes the database).
4. **Production config** (`%prod` in `application.properties`): the port from `PORT`, the database
   from `PGHOST`, `PGPORT`, `PGDATABASE`, `PGUSER`, `PGPASSWORD` — on Railway, references to the
   Postgres service over the private network. `APP_PASSWORD` as before. Flyway migrates at start.
5. **The database is `multisport`**, created once by hand in the Railway Postgres (its template
   creates `railway`).
6. **No personal data in the code.** The migrations create tables only: V2 no longer seeds the
   athlete and V6 no longer sets the thresholds. The athlete row (Garmin display name, user id,
   FTP, LTHR) is inserted by hand, once per database, from the private docs. The tests insert their
   own test athlete. Editing V2 and V6 is safe now: only throwaway databases have run them.
7. **Daily sync: launchd** on the Mac, `pipeline/launchd/com.akhalikov.multisport.sync.plist`,
   runs `sync.sh 3` at 07:30 (last night's HRV and sleep) and 21:30 (the day's workouts).

## Alternatives considered

- **Commit the generated jOOQ code** — the simplest Dockerfile, but every migration needs a
  regenerate-and-commit, and the diffs are noisy.
- **Build on the Mac and upload the jar** (`railway up`) — no build on Railway, but a deploy only
  from the Mac, and no deploy on merge.
- **The official jOOQ plugin with a script** that starts the database — worked, but a fresh
  checkout needed a manual step before the first build.
- **jOOQ `DDLDatabase`** (parse the SQL files, no Postgres) — its parser does not cover all of
  Postgres, so the generated types could differ from the real schema.
- **The web app as its own Railway service** — two services, a CORS setup and a cross-site cookie,
  against ADR 0011's "one origin".
- **Native image** — less memory, a much longer build. After live (go-live plan).

## Consequences

- **A build takes a few minutes longer**: Postgres is installed and the migrations run in every
  build. Docker layer caching keeps Gradle's dependencies.
- **Flyway runs the migrations in the build and in production**, so codegen sees exactly the schema
  production gets.
- **Plugin risk:** `dev.monosoul.jooq-docker` is a one-person project. If it falls behind jOOQ or
  Gradle, the fallback is the official jOOQ plugin plus a script that starts the database.
- **A migration that fails in the build stops the deploy**, before it touches the real database.
- **The dashboard and the API ship together**: no version skew between `web/src/api.ts` and the
  backend.
- **The sync needs the Mac awake** at 07:30 and 21:30. A missed run is caught by the next one
  (`sync.sh 3` covers three days).

## Implementation notes

First deploy, by hand, once:

1. Railway → New project → **Deploy from GitHub repo** → `akhalikov/multisport` (install the GitHub
   app for this repo only). Region **EU West** for both services.
2. Add **Postgres** to the project. Create the database:
   `railway connect Postgres`, then `CREATE DATABASE multisport;`.
3. App service → Variables:
   - `APP_PASSWORD` — `openssl rand -hex 24`, kept in the password manager;
   - `PGHOST=${{Postgres.RAILWAY_PRIVATE_DOMAIN}}`, `PGPORT=5432`,
     `PGUSER=${{Postgres.POSTGRES_USER}}`, `PGPASSWORD=${{Postgres.POSTGRES_PASSWORD}}`,
     `PGDATABASE=multisport`. Don't reference the template's own `PG*` variables
     (`${{Postgres.PGHOST}}` and the rest): from another service they come out empty.
4. App service → Settings → Networking → **Generate domain**.
5. After the first deploy (Flyway has created the tables): insert the athlete row — the SQL is in
   the private docs (`docs/athlete-setup.md`).
6. Mac: `pipeline/.env` → `DATABASE_URL` = the Postgres `DATABASE_PUBLIC_URL`, with the database
   changed to `/multisport` and `?sslmode=require` added. Then the backfill (pipeline/README.md).
7. Mac: install the launchd job (pipeline/README.md).

## Verification

- V1–V6 applied to a real Postgres 16 give 10 tables and no athlete row.
- The pipeline tests (11) pass against Postgres 16 with V1–V6 and their own test athlete; without
  it, 5 fail.
- `npm ci` + `npm run build` + the 17 web tests pass, as in the `web` stage.
- **To do on the Mac**: `docker build .` (this sandbox cannot reach Docker Hub or Maven Central);
  then the first Railway deploy, log in, and the dashboard on real data.
