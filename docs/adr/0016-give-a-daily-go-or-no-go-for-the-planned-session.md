# 0016 — Give a daily go / no-go for the planned session, and lead the dashboard with it

- **Status**: Proposed
- **Date**: 2026-12-16

## Context

The coach writes the week once (ADR 0015, [design](../superpowers/specs/2026-12-09-dashboard-redesign-design.md)
section 5.5). Each morning the only question left is: is today's session still right? Readiness
(`ReadinessCalculator`) already answers how the body is. Nothing joins the two, and the dashboard
still leads with load figures instead of the answer.

## Decision

**The engine compares the readiness verdict with today's planned sessions and gives one call per
session, with a fixed easier swap where one fits. `GET /api/today` sends the sessions with their
calls. The dashboard leads with readiness and today's session, then the week.**

| Verdict | Session | Call | Swap |
|---|---|---|---|
| `GO` | any | `GO` | none |
| `EASY` | not hard | `GO` | none |
| `EASY` | `QUALITY_RIDE`, `LONG_RIDE` | `GO_EASY` | easy ride, at most 60 min, HR zone 2 |
| `EASY` | `BRICK` | `GO_EASY` | its ride part as an easy ride (the whole brick when the run steps have no duration) |
| `EASY` | `QUALITY_RUN`, `LONG_RUN` | `GO_EASY` | easy run, same time and distance, HR zone 2 |
| `EASY` | `BENCHMARK` | `MOVE` | none: move the test to another day |
| `REST` | `REST`, `WALK` | `GO` | none |
| `REST` | anything else | `NO_GO` | rest, or an easy walk |
| `INSUFFICIENT_DATA` | any | `NO_CALL` | none |

- The swap is a proposal. It is not stored, and the plan keeps what the coach wrote, so the coach
  reads the real plan when it writes next week. A swap is always easier than the session, so it
  cannot break a rule the week kept.
- `GET /api/today` keeps its body and gains `sessions`: one entry per session planned today, as
  `{"session": {…}, "call": "GO_EASY", "swap": {…} | null}`. `session` and `swap` have the shape of a
  session in `GET /api/weeks/{monday}/sessions` (ADR 0015). A day without sessions gives `[]`.
  `ReadinessQuery` reads today's sessions too, so it stays the one use case behind the endpoint.
- Dashboard, top to bottom: **Readiness** (blaze, body check, the reasons folded under "Why") beside
  **Today's session** (title, sport and time, the call and its swap, the steps, the coach's note);
  **This week** below; then Fitness (now with the load figures that left the readiness panel),
  Season, Easy vs hard and Gates. Clicking a day in the week shows that day in the session panel,
  with "Back to today".
- The session panel reads the week, not `/api/today`, so it still shows the plan (without a call)
  when readiness fails.

## Alternatives considered

- **Only flag a no-go.** Artur would have to work out the easy version himself each time.
- **Ask the coach to re-plan the day.** It runs the AI every morning for a decision a short table can
  make, and it rewrites the plan the coach reads next week.
- **Store the swap.** The plan would stop saying what was planned. Done / missed comes later, from
  activities.
- **Compute the call in the web.** It would copy the engine's rules into TypeScript.

## Consequences

- The morning answer is on one screen, without scrolling, at 1440 × 900.
- A missed key session is not moved; the coach sees it next week.
- The panels share one load of `/api/today` and one of the week, so the body check reloads readiness
  and the calls together.

## Implementation notes

- Engine: `engine/plan/DailyCall.kt` (`Call`, `SessionCall`, `DailyCall.of(verdict, sessions)`).
- `ReadinessQuery` returns `ReadinessToday(readiness, sessionCalls)`; `TodayMapper` reuses
  `WeekSessionsMapper.toSessionResponse`.
- Web: `panels/SessionPanel.tsx`, `sessions.ts` (sport words, step lines); `Dashboard` owns the
  today and week loads; `TodayPanel` is the readiness panel and exports `LoadFigures`.

## Verification

- `DailyCallTest`: every row of the table.
- `TodayResourceTest`: a quality ride today on an `EASY` day comes back as `GO_EASY` with a 60-minute
  easy ride.
- Web tests: the session with its steps, note and swap; picking another day and going back; the plan
  without a call when `/api/today` fails; the week strip through the dashboard.
- Screenshots at 1440 × 900, light and dark, in `docs/superpowers/screenshots/`.
