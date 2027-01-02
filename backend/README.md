# multisport-backend

Kotlin + Quarkus (3.33 LTS) + Gradle + jOOQ. Owns the DB schema via Flyway
(ADR 0005); v2 schema (ADR 0006) will land as the first migrations.

Persistence workflow: **Flyway migrate → `generateJooqClasses` → typed queries.**
Generated Kotlin classes land in `build/generated-sources/jooq` (never committed). The build
regenerates them when a migration changes, and the compiler finds the broken queries.

## Prerequisites

- JDK 21 — `sdk install java 21-tem` (SDKMAN already in use on this machine)
- Gradle (once): `sdk install gradle`, then generate the wrapper — see below

## First run

```bash
cd backend
gradle wrapper            # generates ./gradlew — commit the wrapper files
./gradlew quarkusDev      # dev mode: live reload at http://localhost:8080
```

Then:

- `GET http://localhost:8080/q/health` → liveness + readiness, incl. the DB check

## Training engine (`multisport.engine`)

Pure Kotlin — no I/O, no Quarkus — so it is tested with plain unit tests (ADR 0007).

- `engine.load` — TSS per sport, CTL / ATL / TSB, the morning readiness call, the 80/20 check
- `engine.goals` — goal stack, gates S1–B3 and their detection, go / no-go, "the condition" audit
- `engine.plan` — season planner over the whole goal stack, season + week validators

`ArturGoalStack` and `ArturSeason` are the structured copy of `docs/goals.md` and the
phase map in `docs/training/training-plan-2027.md`. Change them together.

```bash
./gradlew test            # engine tests need no database
```

## API (`/api`)

Five JSON endpoints in front of the engine. The shapes are fixed in
[ADR 0009](../docs/adr/0009-json-api-for-the-engine.md).

| Endpoint                               | Answer                                                          |
|----------------------------------------|-----------------------------------------------------------------|
| `GET /api/today?legsSore=`             | Readiness: go / easy / rest, with reasons                       |
| `GET /api/athlete`                     | The name and the training streak                                |
| `GET /api/season`                      | The planned weeks, the goals, and what the validator found      |
| `GET /api/fitness?from=&to=`           | CTL / ATL / TSB per day, and the weekly 80/20 split             |
| `GET /api/gates`                       | Gates S1–B3, the go / no-go call, this week's breaches          |
| `POST /api/gates/{key}/confirmation`   | The athlete confirms a gate                                     |
| `GET /api/garmin-sync`                 | The last Garmin sync, why it failed, and if one runs now        |
| `POST /api/garmin-sync`                | Starts a sync in the background: 204, or 429 within 5 minutes   |
| `DELETE /api/session`                  | Logs out: removes the session cookie                            |

Every path under `/api` needs the session cookie, except the login. `/q/health` stays open.
`GET /api/login/strava` sends the browser to Strava. Strava sends it back to `/api/login/strava/callback`,
which sets the cookie for the one allowed athlete. The design is in
[ADR 0017](../docs/adr/0017-log-in-with-strava-only.md).

`GarminSyncJob` reads new activities and recovery days from Garmin at 07:30, 10:30 and 21:30, Warsaw time
([ADR 0019](../docs/adr/0019-sync-garmin-inside-the-app-with-the-personal-api.md)). The **Sync now** button
starts the same sync by hand. Only one sync runs at a time. When Garmin does not answer, the job tries
again 7 and 17 minutes later.

TSS is computed on every read, from the thresholds in `athletes`.

The build and the API tests need Docker. Before compiling, `generateJooqClasses`
(`dev.monosoul.jooq-docker`) starts a throwaway Postgres 16, runs the Flyway migrations and generates
the jOOQ classes; it reruns only when a migration changes. In the tests, Dev Services starts its own
Postgres and Flyway migrates it. API tests get their session from `TestSession`: call
`testSession.given()` instead of `given()`.

## Configuration

Dev mode and the tests need no database settings: Dev Services starts Postgres 16 (in dev mode on
port 5433).

| Env var        | Default                                                              |
|----------------|----------------------------------------------------------------------|
| `STRAVA_CLIENT_ID`, `STRAVA_CLIENT_SECRET` | *(none)*; from [strava.com/settings/api](https://www.strava.com/settings/api) |
| `STRAVA_ATHLETE_ID` | *(none)*; the only athlete who can log in                       |
| `SESSION_SECRET` | *(none)*; signs the session cookie, from `openssl rand -hex 32`    |
| `APP_URL`      | *(none)*; where the browser opens the app, without a slash at the end. Locally `http://localhost:5173` |
| `GARMIN_API_KEY` | *(none: the sync is off)*; from [Garmin Connect](https://connect.garmin.com/app/settings/personalApiToken), lasts one year at most |
| `JOOQ_DB_HOST` | *(none — codegen starts a container)*; set only by the Docker build  |

The app does not start without the first five. For `./gradlew quarkusDev`, put them in the git-ignored
`backend/.env`. Invented values are enough, unless you want to log in to the dashboard. The tests set their
own. A new `SESSION_SECRET` ends every session.

In production (Railway) the database comes from `PGHOST`, `PGPORT`, `PGDATABASE`, `PGUSER` and
`PGPASSWORD`, and the port from `PORT`. The image and the first deploy are in
[ADR 0012](../docs/adr/0012-deploy-one-docker-image-to-railway.md).

## Kotlin-for-Java crib notes used in this codebase

- `val` = final variable, `var` = mutable; fields+getters come from constructor params
- `data class` ≈ Java record, plus `copy()` and named args
- Classes are **final by default** → the `allopen` plugin opens `@Path`/`@ApplicationScoped`
  beans so CDI can proxy them (see `build.gradle.kts`)
- Single-expression functions: `fun f() = expr`
- No semicolons, no `new`, string templates: `"hello $name"`
