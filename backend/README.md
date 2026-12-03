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
| `GET /api/season`                      | The planned weeks, and what the validator found                 |
| `GET /api/fitness?from=&to=`           | CTL / ATL / TSB per day, and the weekly 80/20 split             |
| `GET /api/gates`                       | Gates S1–B3, the go / no-go call, this week's breaches          |
| `POST /api/gates/{key}/confirmation`   | The athlete confirms a gate                                     |

Every path under `/api` needs the session cookie, except `POST /api/login`. `/q/health` stays open.
Send `{"password": "..."}` to the login. A right password gives 204 and the cookie. A wrong one gives 401.
The design is in [ADR 0010](../docs/adr/0010-protect-the-api-with-one-password-and-a-session-cookie.md).

TSS is computed on every read, from the thresholds in `athletes`.

The build and the API tests need Docker. Before compiling, `generateJooqClasses`
(`dev.monosoul.jooq-docker`) starts a throwaway Postgres 16, runs the Flyway migrations and generates
the jOOQ classes; it reruns only when a migration changes. In the tests, Dev Services starts its own
Postgres and Flyway migrates it. API tests log in through `TestSession`: call
`testSession.given()` instead of `given()`.

## Configuration

Dev mode and the tests need no database settings: Dev Services starts Postgres 16 (in dev mode on
port 5433).

| Env var        | Default                                                              |
|----------------|----------------------------------------------------------------------|
| `APP_PASSWORD` | *(none — the app does not start without it)*                         |
| `JOOQ_DB_HOST` | *(none — codegen starts a container)*; set only by the Docker build  |

`APP_PASSWORD` is the login password. It is also the key that signs the session cookie, so use a long
random one, for example from `openssl rand -hex 24`. Keep it in a password manager. For
`./gradlew quarkusDev`, put it in the git-ignored `backend/.env`. The tests set their own.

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
