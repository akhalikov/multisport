# CLAUDE.md

Guidance for Claude when working in this repository.

## Communication style

Respond in **simple, plain English (CEFR B2 level)**. Short sentences. Common words. One idea per
sentence. Explain technical terms when they are needed (e.g. "LTHR — the heart rate you can hold
for about an hour"). Keep exact numbers, file paths and product names precise.

## What this is

**Multisport** is the code of a personal training engine and its apps (see README.md):
`backend/` (Kotlin + Quarkus, owns the schema through Flyway), `web/` (the dashboard) and
`pipeline/` (Garmin ingest). It runs on Railway; the database is `multisport` (ADR 0008, 0012).

**This repo is public.** The athlete's training notes, goals and health records live in a separate
**private** repo (`multisport-private`), never here (ADR 0014).

Per-folder rules: [backend/CLAUDE.md](backend/CLAUDE.md), [web/CLAUDE.md](web/CLAUDE.md).

## Hard rules

- **No personal data in the code** — no names, ids, birth dates, body measurements, thresholds,
  readings or real exports, not in migrations, tests or fixtures. Tests and fixtures use invented
  values. The athlete row is inserted by hand into each database (ADR 0012).
- **GPS coordinates are never stored** (ADR 0008): ingest leaves `start/end_lat/lon` NULL and strips
  every `*Latitude` / `*Longitude` key from `source_raw`. Never commit coordinates either.
- **Secrets live in `.env` files** (git-ignored — commit only `*.env.example`).
- **Never point a test database at Railway.**

## Conventions

- **ADRs:** every new code/infra feature is built in its own git worktree (branch off `main`) and
  ships with an ADR (`docs/adr/NNNN-*.md`, from `0000-template.md`) on that branch. Accepted ADRs
  are immutable — supersede, don't edit.
- **Data pipeline (v2, ADR 0006):** base tables store Garmin's **raw SI** (meters, m/s, seconds,
  °C) plus the full payload in `source_raw JSONB`; unit conversion lives in the backend. Ingest
  upserts on `(source, source_activity_id)` and `(athlete_id, date)`, stores every activity type
  plus `daily_recovery`, and tags gear.
- **Links:** relative links throughout.

## Commits and pull requests

- **One task, one branch, one PR.** Claude works on its own branch off `main`. It commits there,
  pushes the branch and opens a PR. This holds for docs-only changes too.
- **Only Artur merges.** Claude never merges its own PR, never pushes to `main` and never
  force-pushes.
- **Commit messages:** one concise **imperative-mood** line per logical change, sentence case,
  **no type prefixes** (no `feat:`/`fix:`), no body. Name specifics and rationale.
- **PR titles** use the same style as commit messages.
- **No AI attribution:** no `Co-Authored-By` trailer in commits, no "Generated with" footer in PRs.
