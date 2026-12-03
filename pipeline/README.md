# pipeline — Garmin → Postgres ingestion (schema v2)

`ingest.py` pulls from Garmin Connect (using the saved tokens at `~/.garminconnect`) and upserts into
the v2 schema (ADR 0006): **every activity type** into `activities`, with `activity_hr_zones` and
`activity_splits`, plus one **`daily_recovery`** row per day (sleep, HRV, resting HR, body battery,
stress). It runs **on this Mac** and writes to the **Railway Postgres** (ADR 0008). Idempotent — the
same script does the backfill and the daily sync.

**GPS coordinates are never stored.** Lat/lon columns stay NULL and every `*Latitude` / `*Longitude`
key is removed from `source_raw` before writing.

## Setup

1. Create the database on Railway and let the backend's Flyway create the v2 tables (or run the
   `backend/src/main/resources/db/migration/V*.sql` files in order).
2. Insert the athlete row (Garmin display name, user id, thresholds) — the SQL lives outside this
   code, in the private docs (ADR 0012).
3. `cp .env.example .env` and set `DATABASE_URL` (with `sslmode=require`).

## Run

Dependencies are ephemeral via `uv` — nothing is installed globally.

```bash
# preview: activity types, gear coverage, and one mapped recovery day. Writes nothing.
uv run --with "garminconnect==0.3.2" --with "psycopg[binary]" --with python-dotenv \
    python pipeline/ingest.py --dry-run

# full backfill: all activities, recovery from 1 July 2026 (~3 Garmin calls per day)
uv run --with "garminconnect==0.3.2" --with "psycopg[binary]" --with python-dotenv \
    python pipeline/ingest.py --recovery-since 2026-07-01

# incremental: last week of both
./pipeline/sync.sh        # last 7 days
./pipeline/sync.sh 14     # last 14 days
```

## Daily sync (launchd)

`launchd/com.akhalikov.multisport.sync.plist` runs `sync.sh 3` at 07:30 and 21:30 from the clean
clone in `~/work-personal/akhalikov/multisport` (ADR 0012). Install it once:

```bash
cp pipeline/launchd/com.akhalikov.multisport.sync.plist ~/Library/LaunchAgents/
launchctl bootstrap gui/$(id -u) ~/Library/LaunchAgents/com.akhalikov.multisport.sync.plist
launchctl kickstart gui/$(id -u)/com.akhalikov.multisport.sync   # one run now, to check
tail ~/Library/Logs/multisport-sync.log
```

A sleeping Mac skips a run; the next one covers the last three days.

Flags: `--since YYYY-MM-DD` (activities; default all), `--recovery-since YYYY-MM-DD` (default last
7 days), `--limit N`, `--page N`, `--skip-recovery`, `--dry-run`.

## Tests

```bash
uv run --with pytest --with "garminconnect==0.3.2" --with "psycopg[binary]" --with python-dotenv \
    pytest pipeline
```

The mapping tests always run. The integration tests need an **empty** Postgres 16 — they drop and
recreate the `public` schema, then apply the migrations and insert a test athlete. They skip when it is not set:

```bash
TEST_DATABASE_URL=postgresql://postgres@localhost:5433/postgres uv run --with pytest --with "garminconnect==0.3.2" --with "psycopg[binary]" --with python-dotenv \
    pytest pipeline
```

⚠️ Never point `TEST_DATABASE_URL` at Railway or the home server.

## Notes

- **Tokens:** expects `~/.garminconnect/garmin_tokens.json` (created by a Garmin login with `garminconnect`).
  If a call 401s, tokens expired — re-auth with `garmin-mcp-auth --force-reauth`.
- **Athlete:** resolved by Garmin display name against `athletes.garmin_display_name`. The row is inserted
  once per database, by hand, before the first run (ADR 0012).
- **Sport:** resolved through `sport_mappings`; an unmapped Garmin type lands as `other` — add a
  mapping row, then re-run.
- **Gear:** every gear type (bikes, shoes), via `get_gear_activities` (one call per item).
- **Recovery day = the morning you wake up.** Sleep and HRV are last night's; resting HR, stress and
  body battery are that calendar day's, so today's row fills up through the day.
- **Rate limits:** Garmin may return 429 if hammered. A failed recovery call is skipped with a warning;
  the next sync fills it.
