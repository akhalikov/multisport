# Architecture Decision Records

This directory records the **WHY** behind significant architecture and design
decisions in the personal training engine "Multisport" — not just what the code does, 
but the context, the options weighed, and the trade-offs accepted.

## Convention

- ADRs cover system/architecture decisions (pipeline, schema, infra, tooling); 
  athletic and gear decisions stay in the private knowledge base.
- Every new **code/infra feature** is built in its own **git worktree** (branch
  isolated from `main`); when it's implemented, an ADR is written and committed on
  that branch so it lands in the PR. Docs-only changes need no ADR.
- Files are named `NNNN-short-kebab-title.md`, numbered sequentially. Start new
  ADRs from [0000-template.md](0000-template.md).
- Format (lightweight [MADR](https://adr.github.io/madr/)): **Status · Context ·
  Decision · Alternatives considered · Consequences · Implementation notes ·
  Verification**.
- Statuses: `Proposed` → `Accepted` | `Rejected`; later `Superseded by NNNN`.
- ADRs are immutable once **Accepted**. To change a decision, write a new ADR that
  **supersedes** the old one (note it in both).

ADRs 0001–0004 were written **retroactively** (Aug 2026) to capture decisions made
before this convention existed — the greenfield build and the shipped pipeline/infra.

## Index

| # | Title | Date | Status   |
|---|-------|------|----------|
| [0001](0001-markdown-knowledge-base-as-source-of-truth.md) | Markdown knowledge base as source of truth | 2026-07-31 | Accepted |
| [0002](0002-mirror-garmin-to-postgres-raw-si-plus-jsonb.md) | Mirror Garmin to Postgres: raw SI + JSONB, conversions in views | 2026-08-06 | Accepted |
| [0003](0003-home-server-docker-compose-postgres-grafana.md) | Home-server deployment: Docker Compose, Postgres 16 + Grafana | 2026-08-06 | Superseded by 0013 |
| [0004](0004-cycling-only-ingestion-with-gear-tagging.md) | Cycling-only ingestion with gear tagging; rides view filters commutes | 2026-08-06 | Accepted |
| [0005](0005-kotlin-quarkus-backend.md) | Backend: Kotlin + Quarkus + Gradle, Flyway migrations | 2026-08-09 | Accepted |
| [0006](0006-multi-sport-multi-athlete-schema.md) | Multi-sport, multi-athlete schema (v2) | 2026-08-09 | Accepted |
| [0007](0007-triathlon-engine-goal-stack.md) | A training engine for the whole goal stack, with web and iPhone clients | 2026-10-29 | Proposed |
| [0008](0008-host-on-railway.md) | Host the app on Railway; ingest from the Mac; strip GPS at ingest | 2026-12-01 | Superseded in part by 0019 |
| [0009](0009-json-api-for-the-engine.md) | Serve the engine through five JSON endpoints | 2026-12-02 | Proposed |
| [0010](0010-protect-the-api-with-one-password-and-a-session-cookie.md) | Protect the API with one password and a signed session cookie | 2026-12-02 | Superseded in part by 0017 |
| [0011](0011-web-app.md) | The web app: a desktop dashboard in React + Vite, trail-blaze design | 2026-12-02 | Superseded in part by 0021 |
| [0012](0012-deploy-one-docker-image-to-railway.md) | Deploy one Docker image to Railway, built with a throwaway Postgres for jOOQ | 2026-12-03 | Superseded in part by 0019 |
| [0013](0013-retire-the-home-server-stack-and-grafana.md) | Retire the home-server stack: Grafana, the v1 Postgres, `db/` and `infra/` | 2026-12-03 | Proposed |
| [0014](0014-split-the-code-into-a-public-repo.md) | Split the code into a public repo; keep the knowledge base private | 2026-12-03 | Proposed |
| [0015](0015-store-planned-sessions-and-check-each-week.md) | Store planned sessions a week at a time, and refuse a week that breaks the rules | 2026-12-09 | Proposed |
| [0016](0016-give-a-daily-go-or-no-go-for-the-planned-session.md) | Give a daily go / no-go for the planned session, and lead the dashboard with it | 2026-12-16 | Proposed |
| [0017](0017-log-in-with-strava-only.md) | Log in with Strava only, and sign sessions with their own secret | 2027-01-01 | Proposed |
| [0018](0018-log-out-from-the-dashboard.md) | Log out from the dashboard | 2027-01-01 | Proposed |
| [0019](0019-sync-garmin-inside-the-app-with-the-personal-api.md) | Sync Garmin inside the app, with Garmin's Personal API | 2027-01-01 | Accepted |
| [0020](0020-register-time-off.md) | Register time off, and let it win over readiness | 2027-01-01 | Accepted |
| [0021](0021-split-the-dashboard-into-pages-with-a-side-menu.md) | Split the dashboard into pages with a side menu | 2027-01-01 | Accepted |
