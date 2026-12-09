# Dashboard redesign: readiness, today's session, this week

- **Status**: Draft, waiting for Artur's approval. No code before that.
- **Date**: 2026-12-09
- **Open**: where the coach runs (section 7). Everything else is the shared core and does not depend
  on that answer.

## 1. Why

Today the dashboard shows the engine's workings: load ratios, fitness curves, the season, the gates.
It does not answer the question of the morning. Artur wants it to answer three things, in this order:

1. **Readiness today.** Can I train hard, easy, or not at all?
2. **Today's session.** What exactly do I do today?
3. **This week.** What does the rest of the week look like?

The engine already answers question 1 (`ReadinessCalculator`, `GET /api/today`). Nothing answers 2
and 3. The season plan stops at weeks: hours per sport per week (`SeasonPlanner`). No part of the
system writes a session for a day.

**Success:** Artur opens the dashboard in the morning and, without scrolling, sees the verdict, the
session for today with its steps, and the seven days of the week. Every planned week keeps the
rules, because the backend refuses a week that breaks them.

## 2. Goals, non-goals, anti-goals

**Goals**

- Store planned sessions per day, in a shape that can go to a Garmin watch later.
- One write endpoint that takes a week of sessions and checks it with `WeekValidator`. A week with an
  `ERROR` finding is refused. A week with only `WARNING` findings is stored, and the warnings show.
- A read endpoint for the week, and today's sessions with a go / no-go call on `GET /api/today`.
- A new dashboard layout: readiness and today's session at the top, the week below them, the current
  panels (fitness, season, gates) further down.
- A coach (a Claude agent) writes **the whole week once**, before it starts (section 7).
- **Each day** the engine checks readiness against today's session and says go or no-go. On a
  no-go it proposes a fixed, easier swap. No AI runs daily (section 5.5).

**Non-goals (this design)**

- Garmin watch sync. The shape is ready for it; the sync is a later design.
- Matching planned sessions to done activities ("done / missed"). Later.
- Editing sessions by hand in the dashboard. The coach writes; Artur talks to the coach.
- The phone. The web app stays desktop-only (ADR 0011).
- `planned_workouts` (V5). It stays an unused mirror of Garmin's calendar. It is not reused here,
  because its key is a Garmin workout id that coach sessions do not have.

**Anti-goals (a failure even if it works)**

- A week on the dashboard that breaks the running rule or puts a hard day after leg strength.
- Personal data in the public repo: no thresholds, zones in watts or bpm, or real sessions in
  migrations, tests, fixtures or the coach's instructions.
- A dashboard that shows nothing useful while the data is missing. Each panel must say plainly what
  is missing.

## 3. Constraints

- Hexagonal layers and Action / Query naming (`backend/CLAUDE.md`). `engine/` stays pure Kotlin.
- No dead code: every slice ships live code (`backend/CLAUDE.md`).
- API rules of ADR 0009: ISO dates, upper-case enums, `null` sent as `null`, "today" is the date in
  `Europe/Warsaw`, one error shape `{"message": …}`.
- Every path under `/api` needs the session cookie (ADR 0010).
- New migration only (V7). Never edit V1–V6.
- Production has no athlete row yet, so `/api/today` answers 500 there. The design must not need
  real data: tests insert their own invented athlete, and the dashboard can be checked against a
  local database with invented sessions.

## 4. Approaches considered

Settled before this doc (Dec 8):

| Question | Options | Picked | Why |
|---|---|---|---|
| Who writes the daily sessions? | (a) a rule-based generator in the engine; (b) a Claude coach; (c) Artur by hand | **(b) Claude coach** | A generator would have to encode the whole training plan; hand-writing is the work Artur wants to stop. The engine keeps the last word through `WeekValidator`. |
| Dashboard or watch first? | (a) dashboard; (b) Garmin watch | **(a) dashboard**, Garmin-compatible shape | The dashboard has no session at all today. The shape keeps the watch open. |
| Where do sessions live? | (a) reuse `planned_workouts`; (b) a new `planned_sessions` table | **(b) new table** | `planned_workouts` mirrors Garmin and is keyed by Garmin's id. |
| How often does the coach write? | (a) the rest of the week every morning; (b) the whole week once | **(b) weekly** (Artur, Dec 9) | A week is the unit the rules check. The daily question is only "is today still right?", and the engine answers it from readiness without a new plan. |
| What does a no-go do? | (a) only flag; (b) flag and propose a fixed swap; (c) ask the coach to re-plan | **(b) flag + swap** (my pick, to confirm) | (a) leaves Artur to work out the easy version himself. (c) runs AI every day for a decision a short rule can make. |

Not settled: where the coach runs (section 7).

## 5. Shared core: backend

### 5.1 Table `planned_sessions` (migration V7)

| Column | Type | Note |
|---|---|---|
| `session_id` | `BIGSERIAL` PK | |
| `athlete_id` | `SMALLINT` FK `athletes` | |
| `date` | `DATE` | the day it is planned for |
| `position` | `SMALLINT` | order within the day, from 1 |
| `kind` | `TEXT` | a `SessionKind` name: `EASY_RIDE`, `QUALITY_RUN`, `BRICK`, `REST`, … |
| `sport` | `TEXT` | a `Sport` name: `CYCLING`, `RUNNING`, … |
| `duration_s` | `INTEGER` | planned duration, seconds (SI, like `activities`) |
| `run_distance_m` | `INTEGER` NULL | the run part, metres. Needed for the 8 km cap |
| `quality_run` | `BOOLEAN` | for a `BRICK`: the run part is quality, not easy |
| `title` | `TEXT` | short, for people: "Sweet spot 3 × 12 min" |
| `description` | `TEXT` NULL | the coach's note: why this session, what to feel |
| `steps` | `JSONB` | the structure, see 5.2. `[]` for a free session |
| `created_at`, `updated_at` | `TIMESTAMPTZ` | |

Unique `(athlete_id, date, position)`. Index `(athlete_id, date)`. No seed rows.

`kind` and `sport` are both stored. Most kinds fix the sport (`EASY_RIDE` is cycling). `BENCHMARK`
does not (an FTP test is a ride, a 5 km test is a run), and Garmin needs the sport of every workout.
The backend refuses a pair that does not fit (a `QUALITY_RUN` that is `CYCLING`). A `BRICK` is stored
as `CYCLING`; its run part is a step with `"sport": "RUNNING"`.

The engine type `PlannedSession` (in `WeekValidator.kt`) gains `sport`, `title`, `description` and
`steps`. `label` becomes `title`. `durationMin` and `runKm` stay as the engine's view; the repository
converts from SI.

### 5.2 Steps: the Garmin-compatible shape

A step list mirrors Garmin's structured workout: warm-up, intervals, recovery, cool-down, and
repeats. Targets are **zones**, never watts or bpm. Zones keep personal thresholds out of the coach's
output and out of the repo, and Garmin's watch maps a zone target to the athlete's own numbers.

```json
[
  { "type": "WARMUP",   "durationS": 900,  "target": { "type": "HR_ZONE", "zone": 2 } },
  { "type": "REPEAT",   "count": 3, "steps": [
      { "type": "INTERVAL", "durationS": 720, "target": { "type": "POWER_ZONE", "zone": 4 } },
      { "type": "RECOVERY", "durationS": 300, "target": { "type": "POWER_ZONE", "zone": 1 } }
  ] },
  { "type": "COOLDOWN", "durationS": 600,  "target": { "type": "NONE" } }
]
```

- `type`: `WARMUP`, `INTERVAL`, `RECOVERY`, `REST`, `COOLDOWN`, `REPEAT`.
- A step ends after `durationS` **or** `distanceM` (one of them). `REPEAT` has `count` and `steps`,
  one level deep.
- `target.type`: `NONE`, `HR_ZONE`, `POWER_ZONE`, `PACE_ZONE`, with `zone` 1–5.
- `sport` on a step: only inside a `BRICK`, to mark the run part.
- `note`: optional free text on any step ("cadence 90+").
- The backend checks the shape and refuses bad steps (400). It does **not** check that the steps add
  up to `duration_s`; the coach sets both. (My call: a check would refuse sessions for rounding.)

### 5.3 Write: `POST /api/weeks/{monday}/sessions`

The coach sends the sessions for one week. The body is a list:

```json
{
  "sessions": [
    { "date": "2026-12-14", "kind": "QUALITY_RIDE", "sport": "CYCLING", "durationS": 4500,
      "runDistanceM": null, "qualityRun": false, "title": "Sweet spot 3 × 12 min",
      "description": "The key ride of the week.", "steps": [ … ] }
  ]
}
```

Rules:

1. `{monday}` must be a Monday. Otherwise 400.
2. Every session is dated inside that week. Otherwise 400.
3. Only the **current week or a later one** (Europe/Warsaw). A week that has passed is a 400.
4. The request **replaces the whole week**. Days not in the request become empty. An empty day
   counts as rest for `WeekValidator`. Normally the coach sends next week once, before Monday. Mid-week
   the coach may send the current week again (illness, travel); then it sends the days already gone
   as they were. (My call: a rule that freezes past days is not worth its code while re-plans are rare.)
5. The backend validates the **whole week**, plus the sessions of the Sunday before (a Sunday leg
   lift is checked against Monday). It calls
   `WeekValidator.validate` with the `WeekType` of that week from the season plan (`LOAD` when the
   week is outside the season) and `ArturGoalStack.CONDITION`.
6. Any `ERROR` finding → **409**, nothing stored. The body is the error shape plus the findings, so
   the coach can fix the week and try again:
   ```json
   { "message": "The week breaks 1 rule.", "findings": [ { "severity": "ERROR", "rule": "strength-then-hard", "date": "2026-12-16", "message": "…" } ] }
   ```
   (My call: 409, "the week conflicts with the rules", not 400, which stays for a malformed request.
   ADR 0009 rule 6 already allows 409. The extra `findings` field is new and goes in the ADR.)
7. Only `WARNING` findings → **200**, stored, and the answer is the same body as the GET (5.4), so
   the caller sees the warnings at once.
8. One transaction (`@Transactional`): delete the week's rows, insert the new ones.

Use case: `CreateWeekSessionsAction`. Name follows `backend/CLAUDE.md`: a CRUD verb plus the noun.
(The replace is a create of the week's plan; `UpdateWeekSessionsAction` is the other fair name. The
builder picks one and keeps it.)

### 5.4 Read: `GET /api/weeks/{monday}/sessions`

```json
{
  "weekStart": "2026-12-14",
  "weekType": "LOAD",
  "targetHours": 10.0,
  "sportHours": { "swim": 1.5, "bike": 5.7, "run": 1.5, "strength": 1.3, "total": 10.0 },
  "plannedHours": { "swim": 1.0, "bike": 6.0, "run": 1.2, "strength": 1.0, "total": 9.2 },
  "sessions": [
    { "date": "2026-12-14", "position": 1, "kind": "QUALITY_RIDE", "sport": "CYCLING", "hard": true,
      "durationS": 4500, "runDistanceM": null, "qualityRun": false,
      "title": "Sweet spot 3 × 12 min", "description": "…", "steps": [ … ] }
  ],
  "findings": [ { "severity": "WARNING", "rule": "key-long-ride", "date": "2026-12-14", "message": "…" } ]
}
```

- `targetHours` and `sportHours` come from the season plan for that week; `null` outside the season.
- `plannedHours` sums the sessions per sport. Strength, climbing and walk count where the season
  counts them; the builder maps them the same way `SportHours` does.
- `hard` is `SessionKind.hard`, sent so the web does not copy the engine's rules.
- `findings` is `WeekValidator` run again on read. It is computed, never stored (ADR 0009: nothing is
  stored that the engine can compute).
- A week with no sessions is 200 with `"sessions": []`.
- Use case: `WeekSessionsQuery`.

Today's sessions, with the day's call, come from `GET /api/today` (5.5).

### 5.5 Daily go / no-go

The plan is written once a week. Each morning the only question is: is today's session still right?
Readiness answers it. The engine compares the verdict with today's sessions and gives one call per
session:

| Verdict | Session | Call | Swap the engine proposes |
|---|---|---|---|
| `GO` | any | **Go** | none |
| `EASY` | not `hard` | **Go** | none |
| `EASY` | `hard` ride (`QUALITY_RIDE`, `LONG_RIDE`) | **Go easy** | Easy ride, at most 60 min, HR zone 2 |
| `EASY` | `hard` run (`QUALITY_RUN`, `LONG_RUN`, `BRICK`) | **Go easy** | Easy run (under the condition's easy HR limit), same distance or less; a brick becomes its ride part, easy |
| `EASY` | `BENCHMARK` | **Move it** | No swap: a test on tired legs is worse than no test. Move it to another day |
| `REST` | anything but `REST` / `WALK` | **No-go** | Rest, or a walk |
| `INSUFFICIENT_DATA` | any | **No call** | none; "Not enough data. Go by feel." |

- The swap is **only a proposal**. It is not stored and the plan does not change. Artur does the swap
  or not. (My call: the stored plan keeps saying what the coach planned, which the coach reads next
  week.)
- A swap is always easier than the session it replaces, so it cannot break a rule the week kept.
- The body check ("legs sore") already feeds the verdict, so "Sore" turns a go into a go-easy.
- A missed key session is **not** moved to another day automatically. The coach sees what happened
  when it writes the next week.
- This lives in the engine as a pure function (e.g. `DailyCall.of(readiness, sessions)`), tested on
  its own. The backend sends the result, so the web does not copy the rules.

Where it is sent: `GET /api/today` keeps its body and gains `sessions`: today's planned sessions,
each with its `call` (`GO`, `GO_EASY`, `MOVE`, `NO_GO`, `NO_CALL`) and an optional `swap`
(`kind`, `durationS`, `title`, `steps`). `ReadinessQuery` reads today's sessions too, so it stays the
one use case behind the endpoint.

## 6. Shared core: the dashboard

New order, desktop 1280–1440 px:

```
┌───────────────────────────────────────────────────────────────────────────┐
│ Multisport                                         Wednesday, 9 December  │
├───────────────────────┬───────────────────────────────────────────────────┤
│ READINESS             │ TODAY'S SESSION                                    │
│ [blaze: EASY]         │ Sweet spot 3 × 12 min · Cycling · 1 h 15          │
│ Keep it easy today.   │ GO EASY · swap: easy ride ≤ 60 min, HR zone 2     │
│ Legs? [Fine] [Sore]   │ 15 min  warm-up        HR zone 2                  │
│ Why ▸ (reasons)       │ 3 ×  12 min interval   power zone 4               │
│                       │       5 min recovery   power zone 1               │
│                       │ 10 min  cool-down                                  │
│                       │ Coach: "The key ride of the week…"                │
├───────────────────────┴───────────────────────────────────────────────────┤
│ THIS WEEK  · Load week · planned 9.2 h of 10.0 h                           │
│  Mon      Tue       Wed*      Thu      Fri      Sat        Sun             │
│  Rest     Swim 45m  Ride 75m  Legs 45m Easy 60m Long 3h    Run 40m        │
│                     quality                     ride       easy            │
│  Hours by sport: planned vs target (stacked bar)                           │
│  ⚠ No long ride (or brick) this week.                                      │
├───────────────────────────────────────────────────────────────────────────┤
│ Fitness · Season · Easy vs hard · Gates   (today's panels, unchanged)     │
└───────────────────────────────────────────────────────────────────────────┘
```

- **Readiness** is today's `TodayPanel`, trimmed: blaze, one line, body check, reasons. The load
  figures (ACWR, TSB, TSS) move down into the Fitness section; they are workings, not the answer.
- **Today's session** is the hero beside it: title, sport, duration, the steps as a list, the coach's
  note, and the day's call (5.5): Go, Go easy with the swap, Move it, or No-go. Two sessions on one day show one under the other. No session:
  "Nothing planned today." No plan for the week at all: "No plan for this week yet. The coach writes
  it." A rest day: "Rest day."
- **This week**: seven day columns, today marked, past days dimmed. Each session is a small block with
  the sport colour, the word for the sport, the duration and "quality" or "long" where it applies.
  Colour never carries the meaning alone (`web/CLAUDE.md`). Under it: planned hours against the
  season target per sport, and the warnings.
- Clicking a day in the week shows that day's sessions in the "Today's session" panel, with a
  "Back to today" link. (My call: cheap, and the only way to read a future session's steps.)
- The current Fitness, Season, Easy-vs-hard and Gates panels stay as they are, below.
- Errors stay per panel (`LoadState`), so a 500 from `/api/today` does not blank the week. The week
  also holds today's sessions, so the session panel still shows the plan (without a call) when
  readiness fails.
- `src/api.ts` gains the week types by hand, as `web/CLAUDE.md` says.

## 7. The coach (OPEN: waiting for Artur's A/B answer)

The coach is a Claude agent. **Once a week** (Sunday evening, Europe/Warsaw) it reads the context,
writes next week, and sends it with `POST /api/weeks/{monday}/sessions`. If the answer is 409, it
reads the findings, fixes the week and sends it again, at most 3 times. If it still fails, no week
is stored and the dashboard says "No plan for this week yet."

What the coach needs to read, either way:

- next week from the season plan: block, week type, target hours per sport, focus, events;
- the last 4 weeks: planned sessions against done activities, hours per sport, the 80/20 check;
- the readiness trend: verdicts, HRV, resting HR and sleep of the last 14 days;
- the gates and the condition breaches.

The weekly rules are in `WeekValidator`. The coach's instructions say them in words too, so the first
try usually passes. The instructions hold no personal numbers: the context carries them at run time.

| | A: inside the backend | B: a scheduled agent outside the app |
|---|---|---|
| How it runs | A Quarkus `@Scheduled` job builds the context, calls the Claude API, and calls the Action directly | A scheduled Claude agent on Artur's account calls `GET /api/coach/context`, then the POST endpoint |
| Cost | Claude API, billed per call on an API key. Weekly, that is a few calls a week: small | Artur's Claude subscription; no API key |
| Instructions | A prompt in the public repo; a change needs a deploy | Plain text in the scheduled task, or a file in `multisport-private`; edit any time, no deploy |
| Talking to it | No. It runs and writes | Yes. Artur can run it by hand ("plan next week, I'm away Saturday") and ask for changes; it sends the week again |
| New parts | Claude API client, `ANTHROPIC_API_KEY` in Railway, a context builder in Kotlin | `GET /api/coach/context`, a machine token (`COACH_TOKEN` in Railway, sent as `Authorization: Bearer`) accepted only on the two coach endpoints |
| Can fail because | the API key or the API | the scheduled-task service, or its network not allowing the Railway host |

**B in more detail.** The scheduled agent is a Claude Code task on Artur's claude.ai account. It
starts on a schedule (cron) in a cloud container. Its prompt is the coach's instructions. A run:

1. `GET /api/coach/context` with the token: one JSON with everything listed above. The backend builds
   it from the engine, so the coach never queries the database.
2. The agent writes seven days of sessions in the shape of 5.3.
3. `POST /api/weeks/{monday}/sessions`. On 409 it fixes the week and retries.
4. It tells Artur in a short message what the week is and why (the focus, any warning).

The token lives in two places: a Railway variable and the scheduled task's environment secrets. It
can do only these two things. Rotating it is a variable change and a redeploy. `SessionFilter` lets a
request with the right token through on the two coach paths only; every other path still needs the
cookie (ADR 0010 is amended in the same PR).

The coordinator recommends **B**: the instructions stay private and easy to change, and Artur can talk
to the coach. With a weekly coach, A's cost is no longer a real argument against it. A's weak points
are the public, deploy-bound prompt and no conversation.

## 8. Testing

- Engine: unit tests for the new parts (sport / kind fit, step shape, hours per sport). The rules
  themselves are tested already.
- Backend: one integration test per endpoint for the happy path, seeded through the repository with
  an invented athlete. Unit tests for the errors: not a Monday, a past day, bad steps, kind / sport
  mismatch, an `ERROR` week → 409 with findings.
- Web: Testing Library with `mockFetch`: the session panel (steps, rest day, no plan, each call and its swap), the
  week strip, the click-a-day view, and a 500 from `/api/today` that leaves the week visible.
- A screenshot of the new dashboard at 1440 × 900, light and dark, against a local database with
  invented sessions, in the PR.

## 9. Delivery

Each slice is one PR with live code.

1. **Week sessions, backend + week panel.** V7, engine changes, POST and GET, ADR 0015 ("Planned
   sessions, written by a coach and checked per week"), the ADR 0009 table row and error rule, and the
   week panel as the first reader. Artur can fill a week by hand with `curl` to try it.
2. **Daily call and dashboard layout.** `DailyCall` in the engine, `sessions` on `GET /api/today`,
   readiness + today's session at the top, the week below, the rest moved down.
3. **The coach**, as picked in section 7, with its own ADR.

## 10. Left to the builder

- Exact Kotlin names (within `backend/CLAUDE.md`'s rules) and where the step-shape check lives
  (engine, as a pure function, is the expected place).
- How `plannedHours` maps climbing and walking (follow `SportHours`).
- CSS details of the week strip, within the tokens in `styles.css`.
