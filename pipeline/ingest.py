#!/usr/bin/env python3
"""Backfill / sync Garmin activities and daily recovery into Postgres, schema v2 (ADR 0006, 0008).

Stores every activity type, with HR zones and splits, plus one `daily_recovery` row per day
(sleep, HRV, resting HR, body battery, stress). GPS coordinates are never stored (ADR 0008).
Idempotent: upserts on (source, source_activity_id) and (athlete_id, date).

Run (dependencies are ephemeral via uv — nothing is installed globally):

    uv run --with "garminconnect==0.3.2" --with "psycopg[binary]" \\
           --with python-dotenv python pipeline/ingest.py --recovery-since 2026-07-01

Config: ``pipeline/.env`` with ``DATABASE_URL`` (the Railway Postgres, ``sslmode=require``).

Flags: --since, --recovery-since, --limit, --page, --skip-recovery, --dry-run
"""
from __future__ import annotations

import argparse
import contextlib
import os
import sys
from collections import Counter
from datetime import date, datetime, timedelta, timezone
from pathlib import Path

import psycopg
from dotenv import load_dotenv
from garminconnect import Garmin
from psycopg.types.json import Jsonb

TOKEN_DIR = os.path.expanduser(os.getenv("GARMINTOKENS", "~/.garminconnect"))
ENV_PATH = Path(__file__).with_name(".env")
SOURCE = "garmin"
DEFAULT_RECOVERY_DAYS = 7


def without_coordinates(value):
    if isinstance(value, dict):
        return {
            key: without_coordinates(item)
            for key, item in value.items()
            if not key.lower().endswith(("latitude", "longitude"))
        }
    if isinstance(value, list):
        return [without_coordinates(item) for item in value]
    return value


def gmt(timestamp: str | None) -> str | None:
    # Garmin GMT strings are naive 'YYYY-MM-DD HH:MM:SS'; tag them UTC for TIMESTAMPTZ.
    return f"{timestamp}+00:00" if timestamp else None


def from_epoch_ms(milliseconds: int | None) -> datetime | None:
    return datetime.fromtimestamp(milliseconds / 1000, tz=timezone.utc) if milliseconds else None


def activity_row(activity: dict, athlete_id: int, gear: tuple) -> dict:
    gear_uuid, gear_name, gear_make = gear
    activity_type = activity.get("activityType") or {}
    return {
        "source": SOURCE,
        "source_activity_id": str(activity["activityId"]),
        "athlete_id": athlete_id,
        "source_type_key": activity_type.get("typeKey"),
        "name": activity.get("activityName"),
        "start_time_gmt": gmt(activity.get("startTimeGMT")),
        "start_time_local": activity.get("startTimeLocal"),
        "end_time_gmt": gmt(activity.get("endTimeGMT")),
        "duration_s": activity.get("duration"),
        "moving_duration_s": activity.get("movingDuration"),
        "elapsed_duration_s": activity.get("elapsedDuration"),
        "distance_m": activity.get("distance"),
        "avg_speed_mps": activity.get("averageSpeed"),
        "max_speed_mps": activity.get("maxSpeed"),
        "elevation_gain_m": activity.get("elevationGain"),
        "elevation_loss_m": activity.get("elevationLoss"),
        "avg_hr": activity.get("averageHR"),
        "max_hr": activity.get("maxHR"),
        "calories": activity.get("calories"),
        "aerobic_te": activity.get("aerobicTrainingEffect"),
        "anaerobic_te": activity.get("anaerobicTrainingEffect"),
        "te_label": activity.get("trainingEffectLabel"),
        "training_load": activity.get("activityTrainingLoad"),
        "location_name": activity.get("locationName"),
        "workout_id": activity.get("workoutId"),
        "gear_uuid": gear_uuid,
        "gear_name": gear_name,
        "gear_make": gear_make,
        "source_raw": Jsonb(without_coordinates(activity)),
    }


def upsert_activity(cursor, row: dict) -> int:
    columns = list(row)
    updates = ", ".join(f"{column} = EXCLUDED.{column}" for column in columns if column not in ("source", "source_activity_id"))
    cursor.execute(
        f"INSERT INTO activities ({', '.join(columns)}, sport_id) "
        f"VALUES ({', '.join(['%s'] * len(columns))}, "
        "  COALESCE((SELECT sport_id FROM sport_mappings WHERE garmin_type_key = %s),"
        "           (SELECT sport_id FROM sports WHERE sport_key = 'other'))) "
        f"ON CONFLICT (source, source_activity_id) DO UPDATE SET {updates}, sport_id = EXCLUDED.sport_id, ingested_at = now() "
        "RETURNING activity_id",
        [row[column] for column in columns] + [row["source_type_key"]],
    )
    return cursor.fetchone()[0]


def upsert_hr_zones(cursor, activity_id: int, activity: dict) -> int:
    zone_count = 0
    for zone in range(1, 6):
        seconds = activity.get(f"hrTimeInZone_{zone}")
        if seconds is None:
            continue
        cursor.execute(
            "INSERT INTO activity_hr_zones (activity_id, zone, seconds) VALUES (%s, %s, %s) "
            "ON CONFLICT (activity_id, zone) DO UPDATE SET seconds = EXCLUDED.seconds",
            (activity_id, zone, seconds),
        )
        zone_count += 1
    return zone_count


SPLIT_COLUMNS = (
    ("no_of_splits", "noOfSplits"),
    ("distance_m", "distance"),
    ("duration_s", "duration"),
    ("average_speed_mps", "averageSpeed"),
    ("max_speed_mps", "maxSpeed"),
    ("total_ascent_m", "totalAscent"),
    ("elevation_loss_m", "elevationLoss"),
    ("num_climb_sends", "numClimbSends"),
    ("num_falls", "numFalls"),
)


def upsert_splits(cursor, activity_id: int, activity: dict) -> int:
    split_count = 0
    for split in activity.get("splitSummaries") or []:
        split_type = split.get("splitType")
        if not split_type:
            continue
        columns = ["activity_id", "split_type"] + [column for column, _ in SPLIT_COLUMNS]
        values = [activity_id, split_type] + [split.get(garmin_key) for _, garmin_key in SPLIT_COLUMNS]
        updates = ", ".join(f"{column} = EXCLUDED.{column}" for column, _ in SPLIT_COLUMNS)
        cursor.execute(
            f"INSERT INTO activity_splits ({', '.join(columns)}) VALUES ({', '.join(['%s'] * len(columns))}) "
            f"ON CONFLICT (activity_id, split_type) DO UPDATE SET {updates}",
            values,
        )
        split_count += 1
    return split_count


def recovery_row(athlete_id: int, day: date, sleep: dict | None, hrv: dict | None, stats: dict | None) -> dict | None:
    sleep, hrv, stats = sleep or {}, hrv or {}, stats or {}
    daily_sleep = sleep.get("dailySleepDTO") or {}
    hrv_summary = hrv.get("hrvSummary") or {}
    if not (daily_sleep.get("sleepTimeSeconds") or hrv_summary or stats.get("restingHeartRate")):
        return None
    sleep_score = ((daily_sleep.get("sleepScores") or {}).get("overall") or {}).get("value")
    return {
        "athlete_id": athlete_id,
        "date": day,
        "sleep_start": from_epoch_ms(daily_sleep.get("sleepStartTimestampGMT")),
        "sleep_end": from_epoch_ms(daily_sleep.get("sleepEndTimestampGMT")),
        "sleep_seconds": daily_sleep.get("sleepTimeSeconds"),
        "sleep_score": sleep_score,
        "deep_seconds": daily_sleep.get("deepSleepSeconds"),
        "rem_seconds": daily_sleep.get("remSleepSeconds"),
        "light_seconds": daily_sleep.get("lightSleepSeconds"),
        "awake_seconds": daily_sleep.get("awakeSleepSeconds"),
        "hrv_overnight_ms": hrv_summary.get("lastNightAvg"),
        "hrv_status": hrv_summary.get("status"),
        "hrv_weekly_avg_ms": hrv_summary.get("weeklyAvg"),
        "resting_hr": stats.get("restingHeartRate") or sleep.get("restingHeartRate"),
        "body_battery_wake": stats.get("bodyBatteryAtWakeTime"),
        "body_battery_high": stats.get("bodyBatteryHighestValue"),
        "body_battery_low": stats.get("bodyBatteryLowestValue"),
        "stress_avg": stats.get("averageStressLevel"),
        "source_raw": Jsonb(without_coordinates({"sleep": sleep, "hrv": hrv, "stats": stats})),
    }


def upsert_recovery(cursor, row: dict) -> None:
    columns = list(row)
    updates = ", ".join(f"{column} = EXCLUDED.{column}" for column in columns if column not in ("athlete_id", "date"))
    cursor.execute(
        f"INSERT INTO daily_recovery ({', '.join(columns)}) VALUES ({', '.join(['%s'] * len(columns))}) "
        f"ON CONFLICT (athlete_id, date) DO UPDATE SET {updates}, ingested_at = now()",
        [row[column] for column in columns],
    )


def athlete_id_for(cursor, garmin_display_name: str) -> int:
    cursor.execute("SELECT athlete_id FROM athletes WHERE garmin_display_name = %s", (garmin_display_name,))
    found = cursor.fetchone()
    if found is None:
        sys.exit(f"No athlete with garmin_display_name = {garmin_display_name!r}. Insert the athlete row first (ADR 0012).")
    return found[0]


def build_gear_map(garmin: Garmin) -> dict[int, tuple]:
    activity_id_to_gear: dict[int, tuple] = {}
    profile_number = (garmin.get_device_last_used() or {}).get("userProfileNumber")
    if not profile_number:
        print("WARN: no userProfileNumber; gear will be null", file=sys.stderr)
        return activity_id_to_gear
    for gear in garmin.get_gear(profile_number) or []:
        gear_tuple = (gear.get("uuid"), gear.get("displayName"), gear.get("customMakeModel"))
        try:
            gear_activities = garmin.get_gear_activities(gear_tuple[0]) or []
        except Exception as error:  # retired gear can 404; keep going
            print(f"WARN: gear activities failed for {gear_tuple[1]!r}: {error}", file=sys.stderr)
            gear_activities = []
        for gear_activity in gear_activities:
            if gear_activity.get("activityId") is not None:
                activity_id_to_gear[gear_activity["activityId"]] = gear_tuple
    return activity_id_to_gear


def fetch_activities(garmin: Garmin, page: int, limit: int | None) -> list[dict]:
    activities: list[dict] = []
    start = 0
    while True:
        wanted = page if limit is None else min(page, limit - len(activities))
        if wanted <= 0:
            break
        batch = garmin.get_activities(start, wanted)
        if not batch:
            break
        activities.extend(batch)
        if len(batch) < wanted:
            break
        start += len(batch)
    return activities


def fetch_recovery_day(garmin: Garmin, day: date) -> tuple:
    iso_day = day.isoformat()
    payloads = []
    for fetch in (garmin.get_sleep_data, garmin.get_hrv_data, garmin.get_stats):
        try:
            payloads.append(fetch(iso_day))
        except Exception as error:  # one failed call skips one field group; the next sync fills it
            print(f"WARN: {fetch.__name__}({iso_day}) failed: {error}", file=sys.stderr)
            payloads.append(None)
    return tuple(payloads)


def days_from(first_day: date, last_day: date) -> list[date]:
    return [first_day + timedelta(days=offset) for offset in range((last_day - first_day).days + 1)]


def ingest(garmin, connection, activities: list[dict], gear_map: dict, recovery_days: list[date]) -> Counter:
    counts: Counter = Counter()
    with connection.cursor() as cursor:
        athlete_id = athlete_id_for(cursor, garmin.display_name)
        for activity in activities:
            if activity.get("activityId") is None:
                continue
            row = activity_row(activity, athlete_id, gear_map.get(activity["activityId"], (None, None, None)))
            activity_id = upsert_activity(cursor, row)
            counts["activities"] += 1
            counts["hr_zones"] += upsert_hr_zones(cursor, activity_id, activity)
            counts["splits"] += upsert_splits(cursor, activity_id, activity)
        for day in recovery_days:
            row = recovery_row(athlete_id, day, *fetch_recovery_day(garmin, day))
            if row is None:
                counts["recovery_days_empty"] += 1
                continue
            upsert_recovery(cursor, row)
            counts["recovery_days"] += 1
    connection.commit()
    return counts


def print_dry_run(garmin: Garmin, activities: list[dict], gear_map: dict, recovery_days: list[date]) -> None:
    by_type = Counter((activity.get("activityType") or {}).get("typeKey") or "?" for activity in activities)
    for type_key, count in by_type.most_common():
        print(f"  [type] {count:4d}  {type_key}", file=sys.stderr)
    tagged = sum(1 for activity in activities if activity.get("activityId") in gear_map)
    print(f"  [gear] {tagged} of {len(activities)} activities have gear", file=sys.stderr)
    if recovery_days:
        last_day = recovery_days[-1]
        row = recovery_row(0, last_day, *fetch_recovery_day(garmin, last_day))
        print(f"  [recovery] {len(recovery_days)} days; sample {last_day}:", file=sys.stderr)
        for column, value in (row or {}).items():
            if column not in ("athlete_id", "source_raw"):
                print(f"      {column:18s} {value}", file=sys.stderr)


def main() -> None:
    parser = argparse.ArgumentParser(description="Backfill/sync Garmin activities and daily recovery into Postgres (v2).")
    parser.add_argument("--since", help="only activities on/after YYYY-MM-DD (local); default: all")
    parser.add_argument("--recovery-since", help=f"recovery from YYYY-MM-DD; default: last {DEFAULT_RECOVERY_DAYS} days")
    parser.add_argument("--limit", type=int, default=None, help="fetch only the N most-recent activities")
    parser.add_argument("--page", type=int, default=100, help="Garmin page size (default 100)")
    parser.add_argument("--skip-recovery", action="store_true", help="activities only")
    parser.add_argument("--dry-run", action="store_true", help="fetch + report, write nothing")
    args = parser.parse_args()

    load_dotenv(ENV_PATH)
    dsn = os.getenv("DATABASE_URL")
    if not dsn and not args.dry_run:
        sys.exit(f"DATABASE_URL not set (expected in {ENV_PATH} or the environment)")

    garmin = Garmin()
    with open(os.devnull, "w") as devnull, contextlib.redirect_stdout(devnull):
        garmin.login(TOKEN_DIR)

    activities = fetch_activities(garmin, page=args.page, limit=args.limit)
    if args.since:
        activities = [activity for activity in activities if (activity.get("startTimeLocal") or "") >= args.since]
    gear_map = build_gear_map(garmin)

    today = date.today()
    recovery_start = date.fromisoformat(args.recovery_since) if args.recovery_since else today - timedelta(days=DEFAULT_RECOVERY_DAYS)
    recovery_days = [] if args.skip_recovery else days_from(recovery_start, today)
    print(f"Fetched {len(activities)} activities; {len(recovery_days)} recovery days to read", file=sys.stderr)

    if args.dry_run:
        print_dry_run(garmin, activities, gear_map, recovery_days)
        return

    with psycopg.connect(dsn) as connection:
        counts = ingest(garmin, connection, activities, gear_map, recovery_days)
    print(
        f"Upserted {counts['activities']} activities, {counts['hr_zones']} hr-zone rows, {counts['splits']} split rows, "
        f"{counts['recovery_days']} recovery days ({counts['recovery_days_empty']} days without data)",
        file=sys.stderr,
    )


if __name__ == "__main__":
    main()
