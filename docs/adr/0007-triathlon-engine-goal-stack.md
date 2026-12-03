# 0007 — A training engine for the whole goal stack, with web and iPhone clients

- **Status**: Proposed
- **Date**: 2026-10-29
- **Changes**: `roadmap-ideas.md` (private docs) "Deliberately not taking" — the iOS app and
  triathlon logic are now in scope

## Context

The goals changed. On Oct 6, 2026 an **IRONMAN 70.3 (July 2028)** became a dated goal,
with a benchmark ladder (gates S1–B3) and a go / no-go date in March 2028 — see
`goals.md` (private docs). The Tatra Loop (31 July 2027) stays the A-goal, and **"the condition"**
says triathlon work must not take load from it before August 2027.

Until now the coaching logic lived only in Markdown: the season plan, the week validation
checklist, the recovery gates. Claude applied it by reading the docs. That works, but nothing
checks a week automatically, nothing computes load, and nothing notices when a gate is reached.

Artur wants a web dashboard first, then an iPhone app.

**Prior art: [gAmUssA/iron-trainer](https://github.com/gAmUssA/iron-trainer).** A mature app on a
very similar stack. Its ideas are good (TSS / CTL / ATL / TSB, ACWR readiness, an LLM planner
inside a rule-based validator). Two limits:

- **The repo has no licence file**, so by default all rights are reserved. We take ideas and
  read its ADRs. **We do not copy its code.**
- Its planner assumes **one race**, a fixed 20 / 50 / 30 swim / bike / run split, and one
  straight build. Here there are two seasons in a row, plus strength and climbing, plus
  personal placement rules.

## Decision

Build a **training engine in Kotlin**, inside `backend/` (package `multisport.engine`). It plans
the **whole goal stack** — Tatra 2027 → sprint triathlon (Aug 2027) → 70.3 (Jul 2028) — not
only the 70.3.

- **Single athlete for now.** The schema is already multi-athlete ready (ADR 0006); no auth,
  no onboarding, no generic race setup yet.
- **Pure functions first.** The engine has no I/O and no Quarkus dependency, so it is easy to
  test. REST resources and jOOQ repositories wrap it later.
- **Rules before AI.** A deterministic planner and validators come first. A Claude-written plan
  may come later, but it must pass the same validators.
- **Clients:** a **React + Vite + TypeScript** web dashboard, then a **SwiftUI** iPhone app. Both
  read the same JSON API. The engine stays on the server.

### What the engine contains (first slice)

| Package | What | Encodes |
|---|---|---|
| `engine.load` | TSS per sport (power → pace → HR → estimate), CTL / ATL / TSB, the morning readiness call (ACWR + overnight data + the body check), 80/20 intensity check | weekly-plan.md "Recovery gates" and principle 1 |
| `engine.goals` | Goal stack, gates S1–B3, gate detection from activities, go / no-go, audit of "the condition" | goals.md |
| `engine.plan` | Season planner over all goals, season validator, week validator | training-plan-2027.md phase map, weekly-plan.md "Week validation checklist" |

## Alternatives considered

- **Plan the 70.3 only** — simpler, but a 70.3 plan starting now would add run and swim
  volume in 2027. That breaks the condition.
- **Fork iron-trainer** — no licence; it is also Java and Strava-based, and here the source is
  Garmin and the language is Kotlin.
- **Kotlin Multiplatform engine on the phone** — more Kotlin learning, but a much heavier build.
  Not needed while the server is always reachable.
- **Server-rendered web (Qute + htmx)** — fewer moving parts, but the iPhone app needs a JSON API
  anyway, and charts are easier in React.

## Consequences

- The goal stack exists twice: in goals.md (source of truth, ADR 0001) and in
  `ArturGoalStack.kt`. **Change both in the same commit** until goals move into the database.
- **No race is chosen yet** for the sprint (gate T1) or the 70.3 — the named races were dropped
  on Dec 1, 2026. Both dates are placeholders (Sat 21 Aug 2027, Sun 16 July 2028). The bridge
  block and the 70.3 taper move when real races are picked.
- **"The condition" since Nov 4, 2026:** two runs a week, each ≤ 8 km — one easy (HR ≤ 140), and at
  most one quality run, only off the bike. The audit of done activities uses average HR above 140
  as a stand-in for "quality", because summary data has no run-type flag.
- Gate detection only proposes a **candidate**. Summary data cannot prove "continuous", so the
  athlete confirms. Only confirmed gates count for go / no-go.
- TSS for strength is an estimate. It measures systemic load only. Structural leg fatigue is
  handled by the week validator, not by TSS (the Oct 7–8, 2026 lesson).
- New work follows: ingest all sports + daily recovery, REST API, the web app, then iOS.

## Implementation notes

- `backend/src/main/kotlin/multisport/engine/` — `Sport.kt`, `load/`, `goals/`, `plan/`.
- `ArturGoalStack` and `ArturSeason` hold the personal data (goals, gates, block calendar).
- Planner values (start hours, 5% ramp, 3:1 cycles, Phase B sport split) are constants in
  `SeasonPlanner`; block ceilings are on `Block`. They are starting values, to be tuned from real data.
- Code follows `backend/CLAUDE.md` (cleanup, Dec 1, 2026: behaviour checked unchanged against a
  431-line snapshot of the planner and every rule message).

## Verification

- 49 unit tests in `backend/src/test/kotlin/multisport/engine/`. Two of them check documented
  examples: the **winter template** from weekly-plan.md passes with zero findings, and the
  **Oct 7–8, 2026** week (deadlifts, then a tempo ride) is caught as an error.
- The generated season plan passes its own validator with zero errors.
- Run: `./gradlew test` from `backend/`.
