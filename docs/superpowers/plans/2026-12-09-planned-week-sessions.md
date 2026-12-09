# Planned week sessions (slice 1) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Store a week of planned sessions, check it with `WeekValidator` on write, serve it back, and
show it on the dashboard as a week strip.

**Architecture:** The engine owns the session shape (`PlannedSession`, `WorkoutStep`) and the week
(`PlannedWeek.of`: season week + findings). One Action writes a week, one Query reads it, one resource
serves both. The web gets a `WeekPanel`.

**Tech stack:** Kotlin 2.2, Quarkus 3.33, jOOQ, Flyway; React 18 + Vite + TypeScript.

**Spec:** [2026-12-09-dashboard-redesign-design.md](../specs/2026-12-09-dashboard-redesign-design.md),
sections 5.1–5.4 and 6 (week strip only). Delivery slice 1 of section 9.

## Global constraints

- Hexagonal layers, Action / Query naming, `Params` built inline in the resource (`backend/CLAUDE.md`).
- No personal data: tests use the invented athlete of `AthleteTestRepository`.
- New migration V7 only. SI units in the database (seconds, metres).
- API rules of ADR 0009: ISO dates, upper-case enums, nulls sent as `null`, "today" in Europe/Warsaw.

## Review focus

- A week that only breaks a rule against the Sunday before (a Sunday leg lift, then a hard Monday) → 409.
- A request that is a valid week but empty → 200, the week is cleared.
- A second POST for the same week → it replaces the first, no duplicate rows.
- The current week, half gone → accepted (the past is not frozen, spec 5.3 rule 4).
- A week outside the season → 200 with `weekType`, `targetHours`, `sportHours` all `null`.

---

### Task 1: Engine — session shape, steps, the planned week

**Files:** modify `engine/plan/WeekValidator.kt`, `engine/plan/ArturSeason.kt`; create
`engine/plan/WorkoutStep.kt`, `engine/plan/PlannedWeek.kt`; test `engine/plan/PlanTest.kt`.

**Produces:**
- `SessionKind.sport: Sport?` — the sport a kind fixes; `null` for `REST` and `BENCHMARK`.
- `PlannedSession(date, kind, durationS: Int, runDistanceM: Int? = null, title: String? = null,
  qualityRun = false, sport: Sport? = kind.sport, description: String? = null,
  steps: List<WorkoutStep> = emptyList())` with `durationMin` and `runKm` derived, and
  `shapeProblems(): List<String>`.
- `WorkoutStep(type: StepType, durationS: Int?, distanceM: Int?, target: StepTarget?, count: Int?,
  steps: List<WorkoutStep>, sport: Sport?, note: String?)`, `StepTarget(type: TargetType, zone: Int?)`.
- `ArturSeason.week(weekStart): PlanWeek?`.
- `PlannedWeek(weekStart, seasonWeek: PlanWeek?, sessions, findings)` with `plannedHours: SportHours`
  and `PlannedWeek.of(weekStart, sessions, sessionsDayBefore)`.

Tests: the existing week tests keep passing (sessions written in seconds); kind/sport mismatch,
`BENCHMARK` without sport, `REST` with a sport, a step with both or neither of duration and distance,
a zone outside 1–5, a nested `REPEAT`, a step sport outside a `BRICK` each give a problem; planned
hours sum per sport; a week outside the season has no season week and is validated as `LOAD`.

### Task 2: Storage — V7 and the repository

**Files:** create `db/migration/V7__planned_sessions.sql`,
`infrastructure/outbound/PlannedSessionRepository.kt`; modify `TestDatabase.kt`.

**Produces:** `PlannedSessionRepository.getSessions(athleteId, from, to): List<PlannedSession>`
(ordered by date, position) and `updateWeek(athleteId, weekStart, sessions)` (delete the seven days,
insert with `position` per day). Steps go to `steps JSONB` through the Quarkus `ObjectMapper`.

### Task 3: Use cases and the endpoints

**Files:** create `application/CreateWeekSessionsAction.kt`, `application/WeekSessionsQuery.kt`,
`infrastructure/inbound/WeekSessionsResource.kt`, `WeekSessionsRequest.kt`,
`WeekSessionsResponse.kt`, `WeekSessionsMapper.kt`, `WeekBreaksRulesExceptionMapper.kt`; modify
`UseCaseException.kt`, `UseCaseExceptionMapper.kt`.

- `POST /api/weeks/{monday}/sessions`: not a Monday, a past week, a session outside the week or a
  shape problem → 400 `InvalidWeekException`. Any `ERROR` finding → 409 with `message` and `findings`,
  nothing stored. Otherwise store and answer 200 with the GET body. `@Transactional`.
- `GET /api/weeks/{monday}/sessions`: not a Monday → 400; otherwise the week (spec 5.4).
- Tests: unit tests for each 400 and the 409 (nothing written); one integration test per endpoint.

### Task 4: Week panel

**Files:** modify `web/src/api.ts`, `web/src/App.tsx`, `web/src/styles.css`; create
`web/src/panels/WeekPanel.tsx`, `web/src/test/fixtures/week.json`; test `web/src/test/app.test.tsx`.

Seven day columns, today marked, past days dimmed, each session with its sport word and duration,
planned against target hours, the warnings. Empty week: "No plan for this week yet. The coach writes
it." Tests: sessions show under their day; the empty text; a failed load shows the retry.

### Task 5: ADR and docs

ADR 0015 (planned sessions, the endpoints, 409 with findings), index row, a pointer in ADR 0009.
Screenshot at 1440 × 900, light and dark.
