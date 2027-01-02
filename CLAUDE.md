# CLAUDE.md

Rules that are specific to this repo. Folder rules: [backend/CLAUDE.md](backend/CLAUDE.md),
[web/CLAUDE.md](web/CLAUDE.md).

**Before you write code, read the code style and working rules in
[`akhalikov/coding-policy`](https://raw.githubusercontent.com/akhalikov/coding-policy/main/policies.md).**
This repo's files win where the two disagree.

## What this is

**Multisport** is the code of a personal training engine and its apps (see README.md):
`backend/` (Kotlin + Quarkus, owns the schema through Flyway, syncs Garmin) and `web/` (the dashboard).
It runs on Railway; the database is `multisport` (ADR 0008, 0012).

**This repo is public.** The athlete's training notes, goals and health records live in a separate
**private** repo (`multisport-private`), never here (ADR 0014).

## Hard rules

- **No personal data in the code** — no names, ids, birth dates, body measurements, thresholds,
  readings or real exports, not in migrations, tests or fixtures. Tests and fixtures use invented
  values. The athlete row is inserted by hand into each database (ADR 0012).
- **GPS coordinates are never stored** (ADR 0008): the Garmin sync leaves `start/end_lat/lon` NULL and
  strips every `*Latitude` / `*Longitude` key from `source_raw`. Never commit coordinates either.
- **Never point a test database at Railway.**

## Conventions

- **ADRs:** every new code/infra feature ships with an ADR (`docs/adr/NNNN-*.md`, from
  `0000-template.md`) on its branch. Accepted ADRs are immutable — supersede, don't edit.
- **Garmin sync (ADR 0006, 0019):** base tables store Garmin's **raw SI** (meters, m/s, seconds,
  °C) plus the full payload in `source_raw JSONB`; unit conversion lives in the backend. The sync
  upserts on `(source, source_activity_id)` and `(athlete_id, date)`, stores every activity type
  plus `daily_recovery`.
- **Links:** relative links between the files of this repo.

## Commits and pull requests

The merge, commit message and PR title rules differ from `coding-policy` on purpose.

- **One task, one branch off `main`, one PR**, docs-only changes too. Claude commits, pushes the
  branch and opens the PR. It never pushes to `main` and never force-pushes.
- **Claude may merge its own PR if the PR has no unapproved ADR.** A PR with an unapproved ADR waits
  for Artur.
- **Commit messages and PR titles:** one concise **imperative-mood** line per logical change, sentence
  case, **no type prefixes** (no `feat:`/`fix:`), no body. Name specifics and rationale.
