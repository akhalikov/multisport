# 0019 — Sync Garmin inside the app, with Garmin's Personal API

- **Status**: Accepted
- **Date**: 2027-01-01
- **Supersedes**: point 2 of [ADR 0008](0008-host-on-railway.md) (ingest stays on the Mac) and point 7 of
  [ADR 0012](0012-deploy-one-docker-image-to-railway.md) (the daily sync with launchd).

## Context

Artur wants a daily job that brings in his Garmin data with his own API key.

Today `pipeline/ingest.py` does this on the Mac. It uses an unofficial Garmin login, which expired on
Dec 3, and the production database is still empty. ADR 0008 kept it on the Mac because Garmin often blocks
unofficial logins from cloud servers.

Garmin now has an official [Personal API](https://developer.garmin.com/gc-developer-program/personal/personal-api/):

- You create a key in Garmin Connect. It lasts 30, 90 or 180 days, or one year. Garmin sends an e-mail about
  a week before it ends ([FAQ](https://developer.garmin.com/gc-developer-program/personal/personal-faq/)).
- The server swaps the key for a token that lasts up to 24 hours. The API can only read.
- Storing your own data and making training recommendations from it is allowed, if the use is personal and
  non-commercial.
- There are rate limits, but Garmin does not publish the numbers.

### Does it have everything we store today?

Checked field by field against [a copy of Garmin's API description](https://github.com/Likenttt/connect-personal-api-ts/blob/main/spec/openapi.json):

| Data | In the Personal API | Used by the engine |
|---|---|---|
| Activities: time, distance, speed, climb, heart rate, training effect | Yes | Yes |
| Average and normalized power | Yes | Yes, bike training load |
| Time in heart rate zones 1–5 | Yes | Yes, the 80/20 split |
| Split summaries | Yes | No |
| Sleep: length, stages, score | Yes | Yes, the length |
| HRV: last night, weekly average, status | Yes | Yes |
| Resting heart rate | Yes | Yes |
| Body battery and stress | Yes | No |
| **Gear (which bike, which shoes)** | **No** | No |
| **Link from an activity to a Garmin workout** | **No** | No |

**The engine loses nothing.** We lose the gear names, so the app could not count kilometres per bike or
per pair of shoes.

## Decision

**The Quarkus backend reads the Personal API itself, on a schedule, and writes to its own database. The
Python pipeline and the Mac job are removed.**

- **When:** 07:30, 10:30 and 21:30, Warsaw time. The first run brings last night's sleep and HRV. The second
  one is for a late morning. The third one brings the day's training.
- **What one run reads:** activities from 7 days before the newest stored one, and recovery from 3 days
  before the newest stored day. Garmin data can arrive late or change, so these days are read again. A
  second read updates the row and never adds a copy.
- **The history needs no separate step.** When the database is empty, the same run reads all activities, and
  recovery from Jul 1, 2026. It reads the oldest first and saves as it goes. If it stops in the middle, the
  next run continues. The same rule closes the gap after the key was expired for some weeks.
- **Speed:** one request at a time, one second apart. The first run takes a few minutes. When Garmin says
  "too many requests", the run stops and the next one continues.
- **When something fails:** every run is saved with its start, end and error. The dashboard header shows
  one line:
  - `Garmin synced today 07:31`
  - `Garmin sync failed today 07:30. Last good sync: Jan 3, 21:30.`
  - `Garmin refused the key. Create a new one.` with a link to Garmin's key page

  The rest of the dashboard keeps working with the data it has.
- **The key** is the Railway variable `GARMIN_API_KEY`. It is never in the code, the logs or the database.
  Without it the app still starts, the sync is off, and the header says so. Local runs and tests work that way.
- **GPS is still never stored.** The same filter removes every latitude and longitude. The job does not
  download the original activity files, because they contain the route.

## Alternatives considered

- **Keep the Python script and run it as a Railway cron job** (a second service that starts, works and
  stops). Most of the script and its tests stay, so it is less new code. A crash in it cannot touch the app.
  But it is a second service with its own image and its own settings, and Railway
  [no longer accepts `railway.json` for new services](https://docs.railway.com/config-as-code).
  The dashboard would still need backend code to show a failed sync.
- **Keep the Mac job and only swap the login for the key.** The smallest change. But a closed laptop means
  no data in the morning, and the database would need a public address.
- **Keep the unofficial login for the gear names.** Two ways into Garmin, and one of them breaks often.
  Nothing uses the gear today.
- **Use Garmin's own Python client.** It fits only the two Python options. The backend needs one call for the
  token and four kinds of read, which is a small class like `StravaClient`.

## Consequences

- **The Mac is not needed any more.** The database also stays private: no public address, no password in a
  file on the laptop.
- **One language less.** `pipeline/` goes away, and its mapping rules move to Kotlin with their tests.
- **One chore a year:** create a new key and change the Railway variable. If you forget, the header says so,
  and the next run after the change fills the gap.
- **The key opens all your Garmin health data, read-only.** Anyone who can read the Railway variables can use
  it. Deleting the key in Garmin Connect stops it at once.
- **The app must stay awake.** The plan to let the service sleep to save money (go-live plan, "After live")
  would stop the schedule. That change would need the cron service instead.
- **A run that falls into a deploy is lost.** The next one covers it.
- An activity that you edit in Garmin more than a week later, or delete, does not change here. This is the
  same as today.
- The gear and `workout_id` columns stay in the database, empty.

## Implementation notes

**By hand, once:**

1. Insert the athlete row in the production database (private docs, `athlete-setup.md`). Without it the sync
   has nobody to write for, and the dashboard shows errors. This is needed with every option.
2. Create the key at [Garmin Connect](https://connect.garmin.com/app/settings/personalApiToken), with one
   year. Garmin shows it only once.
3. Railway, app service, Variables: add `GARMIN_API_KEY`. Do not paste the key anywhere else.

**In the code:**

- `GarminSyncJob` (`infrastructure/inbound/`) runs `CreateGarminSyncAction` (`application/`), with
  `quarkus-scheduler`, which is a new dependency. `GarminClient` and the two Garmin repositories are in
  `infrastructure/outbound/`. `GarminSyncStatus.tsx` is the line in the header.
- Migration `V8`: the table `garmin_syncs`, with one row per finished run. It only adds a table.
- A 401 from Garmin counts as a refused key. A 403 does not, because it can also mean a blocked server. The
  log has the status of every refused request, and never the key.
- `GET /api/garmin-sync` for the line in the header. Like the rest of `/api`, it needs a login.
- Requests: `activitylist-service/activities/search/activities`, oldest first;
  `sleep-service/sleep/dailySleepSummariesByDate` and `hrv-service/hrv/daily`, one month at a time;
  `usersummary-service/usersummary/daily`, one day at a time, because only this one has the body battery at
  wake-up.
- The sleep answer is flat here. The unofficial API wraps it in `dailySleepDTO`.
- `CLAUDE.md`, the README and the go-live plan stop naming the Mac.

## Verification

- Tests against a fake Garmin: the field mapping, no coordinate in `source_raw`, a second run adds no rows,
  a stopped run continues, a refused key, "too many requests", no key and no athlete.
- The packaged app ran against a fake Garmin, with its clock set just before 07:30 in Warsaw. The run started
  at 07:30:01 and filled an empty database with 140 activities and 186 recovery days. The 10:30 run got a
  refused key, and the header said so. The key was in no log.
- To do after the first real run: compare the number of activities with Garmin Connect, and one day of sleep,
  HRV and resting heart rate with the Garmin app.

Screenshots: [synced, light](../superpowers/screenshots/2027-01-01-garmin-sync-light.png),
[synced, dark](../superpowers/screenshots/2027-01-01-garmin-sync-dark.png),
[refused key](../superpowers/screenshots/2027-01-01-garmin-key-refused-light.png).

**Not checked yet:** nothing here was tried with a real key. The open points are the exact shape of the
answers, the rate limit, and whether Garmin accepts calls from Railway.
[Another project](https://github.com/tubeoism/garmin-api) is built to run the same reads from Cloudflare's
cloud. The first real run settles all three.
