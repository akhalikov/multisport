# 0009 — Serve the engine through five JSON endpoints

- **Status**: Proposed
- **Date**: 2026-12-02

## Context

Go-live step 4 ([go-live-plan.md](../go-live-plan.md)) puts an API in front of the training engine
(ADR 0007). The web app and the iPhone app will both call it. Both need stable JSON, so this ADR fixes
the shapes before the code exists.

The engine is pure Kotlin. It takes plain values and returns plain values. The API reads those values
from Postgres, calls the engine and maps the result to JSON. Nothing is stored that the engine can
compute.

## Decision

Five endpoints under `/api`. Each calls exactly one use case.

| Endpoint | Use case | Engine call |
|---|---|---|
| `GET /api/today` | `ReadinessQuery` | `ReadinessCalculator.compute` |
| `GET /api/season` | `SeasonPlansQuery` | `ArturSeason.plan` + `SeasonValidator.validate` |
| `GET /api/fitness?from&to` | `FitnessQuery` | `Pmc.series` + `IntensityDistribution.weekly` |
| `GET /api/gates` | `GatesQuery` | `GateDetector.evaluate` + `GO_NO_GO.evaluate` + `CONDITION.audit` |
| `POST /api/gates/{key}/confirmation` | `CreateGateConfirmationAction` | writes `gate_confirmations` |

[ADR 0015](0015-store-planned-sessions-and-check-each-week.md) adds two more:
`GET` and `POST /api/weeks/{monday}/sessions`.
[ADR 0016](0016-give-a-daily-go-or-no-go-for-the-planned-session.md) adds `sessions` to `GET /api/today`.
[ADR 0019](0019-sync-garmin-inside-the-app-with-the-personal-api.md) adds `GET /api/garmin-sync`.
`POST /api/garmin-sync` starts that sync by hand. It answers 204 and the sync runs in the background:
`running` in the `GET` is `true` until it ends. A second manual sync within five minutes gets 429.
[ADR 0020](0020-register-time-off.md) adds `GET` and `POST /api/time-off`, and `PUT` and `DELETE /api/time-off/{id}`.
`GET /api/today` can answer the verdict `TIME_OFF`, and the call `OFF` for each session.
[ADR 0021](0021-split-the-dashboard-into-pages-with-a-side-menu.md) adds `GET /api/athlete` and `goals` to
`GET /api/season`. It also gives the gates and goals plain titles, so the texts below are older.

### Rules for every endpoint

1. Every success body is JSON.
2. Dates are ISO (`2026-12-02`). Gate target months are `2027-02`.
3. Enum values are upper-case strings. Each list is given below.
4. A `null` field is sent as `null`. It is never left out.
5. "Today" is the date in `Europe/Warsaw`, the athlete's time zone. The server runs on UTC, so it
   cannot use its own date.
6. Every error from a use case has one shape: `{"message": "..."}`, with status 400, 404 or 409.
   Errors from the framework keep its defaults. A date it cannot parse (`from=banana`) gives 404 with
   an empty body. An unknown path gives 404 with an HTML page.
7. There is no login yet. Go-live step 5 will protect all of `/api`.
   [ADR 0010](0010-protect-the-api-with-one-password-and-a-session-cookie.md) does this. It adds the
   status 401 to rule 6.

### `GET /api/today`

Query parameter: `legsSore` (optional, `true` or `false`). It is the body check from
`weekly-plan.md` (private docs). Nothing stores it yet, so the app sends it with each call.

```json
{
  "date": "2026-12-02",
  "verdict": "EASY",
  "acwr": 1.32,
  "acuteTss": 339.9,
  "chronicWeeklyTss": 258.0,
  "tsb": -24.5,
  "reasons": [
    "Load is climbing fast: 1.32× your usual week. Keep today easy.",
    "Body check says the legs are sore. That wins over the device data — no hard session today.",
    "HRV is below your normal band last night."
  ]
}
```

- `verdict` is `GO`, `EASY`, `REST` or `INSUFFICIENT_DATA`.
- `acwr` is the acute:chronic workload ratio. It is the TSS of the last 7 days divided by the weekly
  average of the last 28 days. It is `null` with less than 28 days of history, or when the usual week
  is under 50 TSS.
- `acuteTss` and `chronicWeeklyTss` are TSS sums. Both windows end yesterday.
- `tsb` is form: fitness (CTL) minus fatigue (ATL). It is `null` when there is no training history.
- `reasons` lists the most severe reason first.

### `GET /api/season`

No parameters. The weeks run from the current week to the last goal. `index` is the week number in the
season. Week 1 starts on Monday 2026-09-28, the start of block A1.

```json
{
  "weeks": [
    {
      "index": 10,
      "weekStart": "2026-11-30",
      "block": "A2_WINTER_BUILD",
      "blockLabel": "Winter build",
      "phase": "A",
      "type": "LOAD",
      "targetHours": 10.0,
      "sportHours": { "swim": 1.5, "bike": 5.7, "run": 1.5, "strength": 1.3, "total": 10.0 },
      "focus": "Where the Tatra goal is won: FTP. Two quality rides a week, 12+ sessions a month.",
      "events": []
    }
  ],
  "assumptions": ["…"],
  "findings": [
    { "severity": "WARNING", "rule": "…", "date": "2027-01-04", "message": "…" }
  ]
}
```

- `block` is the engine name of the block (`A1_BASE` … `B4_TAPER`). `blockLabel` is the text for people.
- `phase` is `A`, `B` or `-` (the bridge between them).
- `type` is `LOAD`, `RECOVERY`, `TAPER` or `RACE`.
- `events` is a list of short texts, for example `Gate S1 window opens: 400 m continuous crawl, pool`
  or a race line. Most weeks have none.
- `sportHours.total` is the sum of the four sport values. It can differ a little from `targetHours`.
  `SeasonValidator` reports a difference above 0.3 h.
- `findings` is the output of `SeasonValidator`. `severity` is `ERROR` or `WARNING`. `date` can be `null`.
  The validator checks the whole season, so a finding can be about a week before the first one in `weeks`.

### `GET /api/fitness`

Query parameters `from` and `to` (both optional, ISO dates). `to` defaults to today. `from` defaults to
90 days before `to`. A `from` after `to` gives 400.

```json
{
  "from": "2026-09-03",
  "to": "2026-12-02",
  "days": [
    { "date": "2026-09-03", "tss": 54.2, "ctl": 38.1, "atl": 49.6, "tsb": -9.8 }
  ],
  "weeks": [
    {
      "weekStart": "2026-08-31",
      "totalHours": 6.4,
      "lowShare": 0.84,
      "moderateShare": 0.06,
      "highShare": 0.1,
      "verdict": "ON_TARGET",
      "message": "84% easy / 10% hard. On target."
    }
  ]
}
```

- `days` has one row for every calendar day from `from` to `to`. A rest day has `tss` 0.
- CTL (fitness, a 42-day average) and ATL (fatigue, a 7-day average) start at the first training day,
  not at `from`. The first row of `days` is therefore already warm.
- `weeks` is the 80/20 check. A week runs Monday to Sunday. The first week starts on the Monday on or
  before `from`. The last week can be the current week, still incomplete. A week with no heart-rate
  zone data is left out, so `weeks` can be shorter than the range.
- `lowShare` is Z1 + Z2, `moderateShare` is Z3 and `highShare` is Z4 + Z5.
- `verdict` is `ON_TARGET`, `SLIGHTLY_HOT`, `TOO_MUCH_INTENSITY`, `GREY_ZONE` or `NO_DATA`.

### `GET /api/gates`

No parameters.

```json
{
  "gates": [
    {
      "key": "S1",
      "title": "400 m continuous crawl, pool",
      "state": "CANDIDATE",
      "evidence": "2026-11-12: 450 m swim — stops cannot be checked from the data. Confirm if it was continuous.",
      "activityIds": ["21000000001"],
      "behindSchedule": false,
      "targetFrom": "2027-02",
      "targetTo": "2027-03"
    }
  ],
  "goNoGo": {
    "goalKey": "ironman-703-2028",
    "decideBy": "2028-03-31",
    "requiredGates": ["S3", "R3", "B2"],
    "decision": "PENDING",
    "missing": ["S3", "R3", "B2"],
    "message": "Still needed by 2028-03-31: S3, R3, B2."
  },
  "condition": {
    "until": "2027-07-31",
    "breaches": [
      { "weekStart": "2026-11-30", "activityId": null, "message": "3 runs this week (limit 2)." }
    ]
  }
}
```

- `state` is `OPEN`, `CANDIDATE` or `PASSED`. Only a confirmation makes a gate `PASSED`.
- `activityIds` are the source (Garmin) activity ids that match the gate.
- `decision` is `GO`, `PENDING` or `DEFER`.
- `condition` is "the condition" from `goals.md` (private docs). `breaches` covers the **current week
  only**. The rules started on Oct 24 and Nov 4, 2026, so older weeks would show breaches of rules
  that did not exist yet.

### `POST /api/gates/{key}/confirmation`

No body. The answer is 201:

```json
{ "gateKey": "S1", "confirmedOn": "2026-12-02" }
```

- An unknown key gives 404. A gate that is already confirmed gives 409. Two requests at the same time are
  safe: one writes the row and the other gets 409.
- `confirmedOn` is today. It is the day the athlete confirms, not the day of the session.
- Any gate can be confirmed in any state. Detection only proposes. The athlete decides.

### How the data is read

1. **One athlete.** The API serves the only row in `athletes`. Step 5 replaces this with the logged-in
   athlete. ADR 0010 keeps one athlete, because one password names no athlete.
2. **TSS is computed on every read**, never stored, because thresholds change. The thresholds are
   `ftp_watts`, `lthr_bike_bpm` and `lthr_run_bpm` from `athletes`, and the resting heart rate. The
   resting heart rate is the mean of the latest 7 nights in `daily_recovery` that have one.
3. **Power.** Normalized power is `source_raw->>'normPower'` and average power is
   `source_raw->>'avgPower'`. Both keys exist in the real data (45 power rides, checked Dec 2, 2026).
4. **No run pace or swim CSS** is stored yet, so the engine falls back to heart rate for those.
5. **A day is the local date** of `start_time_local`.
6. **Sport.** `sports.sport_key` in upper case is the engine's `Sport` name.
7. **The Garmin multisport parent** counts as one activity of sport `other`. The real data has one
   (Oct 18, 2026) and no separate activities for its legs, so there is no double counting.
8. **The 80/20 weeks** use the HR zone seconds of every activity that has zone data. Strength, climbing
   and yoga are included.

## Alternatives considered

- **Send the engine types as JSON.** It is less code, but an engine rename would break both apps. It
  would also put Jackson in the engine. Response classes keep the contract in one place.
- **Store daily TSS in a table.** It goes stale at every FTP change. The full history is about 1,100
  activities and computes in milliseconds.
- **One `/api/dashboard` endpoint.** The phone app refreshes `today` every morning and does not need
  the rest. One failure would also hide the other four answers.
- **A `confirmedOn` field in the POST body.** It would allow "I swam it last week". Nothing needs it
  yet. Add it when it does.
- **`DELETE` on a confirmation.** A wrong confirmation is rare. Fix it in the database by hand for now.

## Consequences

- **The season plan is fixed to block A1, not to today.** `SeasonPlansQuery` plans from 2026-09-28 and
  drops the weeks before the current Monday. The ramp does not restart each week. `index` counts the
  weeks from 2026-09-28, so 2026-11-30 is week 10. The plan does not read the athlete's real hours. A
  missed week does not change the weeks ahead.
- **The recovery weeks differ from the plan doc.** The engine counts 3 load weeks and 1 recovery week
  without a break from 2026-09-28. Its recovery weeks start on 2026-12-14 and 2027-01-11.
  `training-plan-2027.md` (private docs) counts again from 2026-11-30. Its recovery
  weeks (called deloads there) start on 2026-12-21 and 2027-01-18. Its Phase 2 table also numbers
  2026-11-30 as week 1. Align the two before the app shows the plan.
- **The 80/20 weeks count all sports with zone data.** A strength session full of Z2 time pushes the
  low share up. Filter by sport later if this misleads.
- **Each read loads the whole activity history** (about 1,100 rows, about 150 recovery rows). That is
  fine for one athlete. Revisit it if the API ever serves more.
- **Past days are scored with today's thresholds.** Cycling, running and swimming activities use the
  current FTP or LTHR. Other sports use fixed estimates. A score from heart rate also uses the resting
  heart rate of the last 7 nights. A new threshold re-scores the whole history, so the CTL, ATL and TSB
  of past days change. Dated thresholds (rows with a valid-from date) would fix this. Go-live does not
  need them.
- **A fresh checkout needs `./gradlew jooqCodegen` before it compiles.** The generated jOOQ classes
  are not committed. The Railway build must run it (go-live step 7).
- **A confirmation cannot be undone through the API.**
- **A date that cannot be parsed gives 404 with an empty body.** This is the Quarkus default, not our
  error shape. The web app sends only valid dates. If that changes, take the date as text in the
  resource and throw a use case error.

## Implementation notes

- Packages follow `backend/CLAUDE.md`: `application/` holds the use cases, `infrastructure/inbound/`
  holds resources, responses and mappers, `infrastructure/outbound/` holds the jOOQ repositories.
- `DailyLoad` (engine) sums TSS per day. `DailyTss` (application) feeds it for the two Queries that need
  it.
- Use case errors are `UseCaseException`s. One exception mapper turns them into 400, 404 and 409.
- The confirmation is one `INSERT … ON CONFLICT DO NOTHING`. The use case answers 409 when it writes no
  row. A read before the insert lets two requests that arrive together both pass, and the second insert
  then gives 500.
- A `Clock` bean in `Europe/Warsaw` supplies "today". Tests replace it with a fixed clock.
- Dev Services starts the test database. The image is pinned to `postgres:16`, the same major version
  as the home server and Railway.
- Tests listen on a random HTTP port (`%test.quarkus.http.test-port=0`), so parallel sessions do not
  clash on 8081.

## Verification

Checked on Dec 2, 2026.

- `./gradlew build` passes, with no failed test.
- Every endpoint has an integration test. Where an endpoint reads data, the test seeds it through
  repositories. Gate confirmation (`POST`) has its own test.
- A run scored from heart rate has a test too. It pins the resting heart rate rule: the mean of the
  latest 7 nights, rounded.
- The error mapping has unit tests for 400, 404 and 409. A throwaway test over real HTTP confirmed the
  same statuses with the `{"message": "..."}` body, and showed the framework defaults in rule 6.
- A repository test confirms the same gate twice against Postgres. The second insert writes nothing.
  A throwaway test sent 16 parallel confirmations, in 5 rounds. Before the change, 5 to 15
  requests in each round got 500. After the change, each round gave one 201 and fifteen 409.
- The `today` and `season` examples are real output of throwaway test runs. The `today` run used
  synthetic data. The `fitness` and `gates` examples have the same fields and text formats, but their
  values are illustrative. The `findings` example is written by hand, because the current plan has no
  findings.
- On a copy of the real data (1,085 activities), the number cast that the power query uses ran on
  every row without error. 45 activities have `normPower` and `avgPower`. The multisport parent is
  one activity, on Oct 18, 2026.
- **Not done:** a run of the API against a copy of the real data. Do it before go-live step 7, and
  compare the `today` and `fitness` numbers with Garmin.
