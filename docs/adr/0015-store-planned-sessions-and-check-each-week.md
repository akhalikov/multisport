# 0015 — Store planned sessions a week at a time, and refuse a week that breaks the rules

- **Status**: Proposed
- **Date**: 2026-12-09

## Context

The dashboard should answer three questions in order: readiness today, today's session, this week
([design](../superpowers/specs/2026-12-09-dashboard-redesign-design.md)). The engine answers the first.
Nothing answers the other two: the season plan stops at hours per sport per week, and no part of the
system stores a session for a day. `planned_workouts` (V5) mirrors Garmin's calendar and is keyed by
Garmin's workout id, so coach sessions do not fit it.

A Claude coach will write the sessions once a week (design, section 7). The engine already knows the
weekly rules (`WeekValidator`: leg strength before a hard day, the running rule, a rest day, the key
sessions). The rules must hold whatever the coach writes.

## Decision

**Store planned sessions in a new table, write them a whole week at a time, and check every week with
`WeekValidator` before it is stored. A week with an `ERROR` finding is refused with 409 and the
findings.** This is slice 1 of the design: the storage, the two endpoints and a week panel on the
dashboard. The coach and the daily go / no-go come in later PRs.

### Table `planned_sessions` (V7)

One row per session; a day can hold several, ordered by `position`. `kind` is an engine `SessionKind`
and `sport` an engine `Sport`, by name. Durations and distances are SI (seconds, metres), like
`activities`. `steps` is a JSONB list in a Garmin-compatible shape: warm-up, interval, recovery, rest,
cool-down and one level of repeat. Targets are zones 1–5 (heart rate, power or pace), never watts or
bpm: no personal threshold enters the data, and a watch maps a zone to the athlete's own numbers.

### `POST /api/weeks/{monday}/sessions`

Body: `{"sessions": [ … ]}`. Each session has `date`, `kind`, `sport` and `durationS`, and may have
`runDistanceM`, `qualityRun`, `title`, `description` and `steps`.

1. `{monday}` must be a Monday, and the week must not be over (Europe/Warsaw). Otherwise 400.
2. Every session must be inside the week, and its shape must be right: the sport fits the kind
   (`REST` has none, `BENCHMARK` needs one), each step ends on a duration or a distance, each target
   has a zone from 1 to 5, a step names a sport only inside a `BRICK`. Otherwise 400 with every
   problem in `message`.
3. The week is checked with `WeekValidator`, together with the stored sessions of the Sunday before
   (a Sunday leg lift counts against Monday). The week type comes from the season plan (`LOAD`
   outside the season); the condition is `ArturGoalStack.CONDITION`.
4. Any `ERROR` → **409**, nothing stored:
   `{"message": "The week breaks 1 rule.", "findings": [{"severity", "rule", "date", "message"}]}`.
   The findings include the warnings too, so the coach can fix everything in one go. This is the
   only error body with more than `message` (an addition to ADR 0009 rule 6).
5. Otherwise the request **replaces the whole week** in one transaction and the answer is 200 with
   the GET body.

### `GET /api/weeks/{monday}/sessions`

Not a Monday → 400. Otherwise 200:

```json
{
  "weekStart": "2026-12-07",
  "weekType": "LOAD",
  "targetHours": 10.5,
  "sportHours": { "swim": 1.5, "bike": 6.2, "run": 1.5, "strength": 1.3, "total": 10.5 },
  "plannedHours": { "swim": 0.8, "bike": 1.3, "run": 0.7, "strength": 0.8, "total": 3.6 },
  "sessions": [
    { "date": "2026-12-08", "kind": "QUALITY_RIDE", "sport": "CYCLING", "hard": true, "durationS": 4500,
      "runDistanceM": null, "qualityRun": false, "title": "Sweet spot 3 × 12 min",
      "description": "The key ride of the week.", "steps": [ … ] }
  ],
  "findings": [ { "severity": "WARNING", "rule": "key-long-ride", "date": "2026-12-07", "message": "…" } ]
}
```

- `weekType`, `targetHours` and `sportHours` come from the season plan; all three are `null` outside
  the season.
- `plannedHours` sums the sessions per sport, in the four sports of the season plan. A brick counts
  as bike. Climbing and walking are left out, as in the season plan.
- `hard` is `SessionKind.hard`, so the web does not copy the engine's rules.
- `findings` is computed on each read, never stored (ADR 0009: nothing stored that the engine can
  compute). An empty week is 200 with `"sessions": []`.
- Sessions come in date order, and in the order they were sent within a day. `position` is not sent.

Both endpoints sit behind the session cookie like the rest of `/api` (ADR 0010). The coach's machine
token comes with the coach's own ADR.

## Alternatives considered

- **Reuse `planned_workouts`.** Its key is Garmin's workout id, and it is a mirror, not an authoring
  table. Coach sessions have no Garmin id until a watch sync exists.
- **One endpoint per session (POST / PUT / DELETE).** The rules are about a week (a rest day, two
  hard days in a row, the run count). Checking a week that is half written would refuse good plans
  on their way in. A whole week per request is checked once and stored once.
- **Store warnings, or refuse them too.** Warnings (no long ride this week) are advice; a recovery
  week has good reasons for them. They are shown, not enforced, and recomputed on read.
- **400 for a week that breaks a rule.** 400 stays for a request that is malformed. A well-formed week
  that conflicts with the rules is 409, and its body says which rules.
- **Watts and bpm in steps.** They would put personal thresholds into the data and into the coach's
  output. Zones carry the same plan.

## Consequences

- The coach has one contract: send a week, get 200 or the list of what to fix.
- A week can be re-sent at any time while it runs (illness, travel); the coach sends the days already
  gone as they were. Nothing freezes past days; this is accepted while re-plans are rare.
- `WeekValidator` now guards stored data, so a change to a rule can turn a stored week's warning into
  an error on read. The GET shows it; nothing is deleted.
- The JSON request bodies need `jackson-module-kotlin` (version from the Quarkus BOM): without it,
  Jackson ignores Kotlin defaults, and a session without `steps` was a 400.
- Done / missed is not tracked yet; matching sessions to activities is a later design.

## Implementation notes

- Engine: `SessionKind.sport`, `PlannedSession` in SI with `shapeProblems()`, `WorkoutStep`
  (`engine/plan/WorkoutStep.kt`), `PlannedWeek.of(weekStart, sessions, sessionsDayBefore)`
  (`engine/plan/PlannedWeek.kt`), `ArturSeason.week(weekStart)`.
- Use cases: `CreateWeekSessionsAction` (`@Transactional`), `WeekSessionsQuery`.
- Adapters: `WeekSessionsResource`, `WeekSessionsMapper`, `WeekBreaksRulesExceptionMapper`;
  `PlannedSessionRepository` (steps through the Quarkus `ObjectMapper`).
- Web: `api.getWeekSessions`, `panels/WeekPanel.tsx`, a full-width row under Today and Fitness.

## Verification

- Engine unit tests: session shape, kind / sport fit, planned hours, the Sunday-before rule, a week
  outside the season.
- Use case unit tests: not a Monday, a week that is over, a session outside the week, bad steps, a
  week that breaks a rule (409, nothing written).
- Integration tests: one POST and one GET against the throwaway Postgres; the repository replaces a
  week and leaves the days around it.
- Web tests: the week strip, the empty week, the week of the Monday before today, a failed load.
