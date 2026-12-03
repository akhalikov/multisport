# 0014 — Split the code into a public repo; keep the knowledge base private

- **Status**: Proposed
- **Date**: 2026-12-03

## Context

Until now one private repo held both the code (`backend/`, `web/`, `pipeline/`) and the athlete's
knowledge base: training notes, goals, health records, body measurements and GPX routes. The code
stayed private only because of what sat next to it. A public repo makes the engine and its
decisions visible, and Railway then needs access to the code only.

## Decision

**Two repos.**

- **`multisport` (public, MIT)** — the code, the Dockerfile and Railway config, the system ADRs
  (`docs/adr/`) and the go-live plan. It starts with **fresh history**: one first commit, no
  history copied from the private repo, which still holds personal data in old commits.
- **`multisport-private`** — the old repo, renamed: the knowledge base and its full history. The
  code directories are deleted there after the split; the athlete-row SQL
  (`docs/athlete-setup.md`) stays there.

Before the first public commit:

- No personal data in the code: the migrations seed no athlete (ADR 0012).
- Test fixtures use invented numbers (`web/src/test/fixtures/fitness.json` was real training load).
- Links from the ADRs to private docs become plain text ("(private docs)").

## Alternatives considered

- **Make the old repo public** — its history holds health records, measurements and routes.
- **`git filter-repo` to keep the code's history** — the history still holds the old V2 seed (birth
  date, Garmin ids, weight); fresh history is simpler and certain.
- **Keep everything private** — works, but hides the engine and gives Railway access to the notes.

## Consequences

- The code's history before Dec 3, 2026 stays in `multisport-private` only.
- Docs and code link to each other across repos; inside the public repo, private docs are named but
  not linked.
- `ArturGoalStack` and `ArturSeason` still encode one athlete's goals in code. They are plans, not
  personal records; moving them to configuration is a later change.
- Railway connects to the public repo only.

## Implementation notes

1. GitHub: rename `multisport` → `multisport-private`; update the clean clone's remote.
2. Create the public `multisport`; first commit from the assembled folder; push.
3. Clean clones: `akhalikov/multisport` (public), `akhalikov/multisport-private`.
4. In `multisport-private`: delete `backend/`, `web/`, `pipeline/`, `docs/adr/`,
   `docs/go-live-plan.md`, `Dockerfile`, `.dockerignore`, `railway.json`; link to the public repo.

## Verification

- A scan for ids, birth date, body measurements, addresses and e-mail finds none.
- `./gradlew build`, the pipeline tests, `npm test` and `docker build .` pass in the new repo.
