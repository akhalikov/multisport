import os
from datetime import date, datetime, timezone
from pathlib import Path

import psycopg
import pytest

import ingest

MIGRATIONS = Path(__file__).resolve().parents[2] / "backend/src/main/resources/db/migration"
DISPLAY_NAME = "test-athlete-display-name"


def garmin_activity(activity_id=101, type_key="gravel_cycling", **overrides):
    activity = {
        "activityId": activity_id,
        "activityName": "Vistula loop",
        "activityType": {"typeKey": type_key, "typeId": 143, "parentTypeId": 2},
        "startTimeLocal": "2026-11-28 09:00:00",
        "startTimeGMT": "2026-11-28 08:00:00",
        "endTimeGMT": "2026-11-28 10:00:00",
        "duration": 7200.0,
        "movingDuration": 7000.0,
        "elapsedDuration": 7300.0,
        "distance": 50_000.0,
        "averageSpeed": 7.1,
        "maxSpeed": 14.2,
        "elevationGain": 310.0,
        "elevationLoss": 305.0,
        "averageHR": 131.0,
        "maxHR": 165.0,
        "calories": 1200.0,
        "aerobicTrainingEffect": 3.1,
        "anaerobicTrainingEffect": 0.4,
        "trainingEffectLabel": "AEROBIC_BASE",
        "activityTrainingLoad": 142.0,
        "locationName": "Kraków",
        "startLatitude": 50.06,
        "startLongitude": 19.94,
        "endLatitude": 50.07,
        "endLongitude": 19.95,
        "summaryDTO": {"startLatitude": 50.06, "endLongitude": 19.95},
        "ownerDisplayName": DISPLAY_NAME,
        "hrTimeInZone_1": 600.0,
        "hrTimeInZone_2": 4800.0,
        "hrTimeInZone_3": 1200.0,
        "hrTimeInZone_4": 500.0,
        "hrTimeInZone_5": 100.0,
        "splitSummaries": [
            {"splitType": "INTERVAL_ACTIVE", "noOfSplits": 1, "distance": 50_000.0, "duration": 7000.0, "totalAscent": 310.0},
        ],
    }
    activity.update(overrides)
    return activity


SLEEP = {
    "dailySleepDTO": {
        "sleepTimeSeconds": 26_229,
        "sleepStartTimestampGMT": 1_796_078_160_000,
        "sleepEndTimestampGMT": 1_796_106_219_000,
        "deepSleepSeconds": 5_400,
        "lightSleepSeconds": 14_000,
        "remSleepSeconds": 5_100,
        "awakeSleepSeconds": 1_729,
        "sleepScores": {"overall": {"value": 74, "qualifierKey": "FAIR"}},
    },
    "restingHeartRate": 51,
    "avgOvernightHrv": 38.0,
}
HRV = {"hrvSummary": {"calendarDate": "2026-12-01", "lastNightAvg": 38, "weeklyAvg": 40, "status": "BALANCED"}}
STATS = {
    "restingHeartRate": 53,
    "averageStressLevel": 26,
    "bodyBatteryHighestValue": 79,
    "bodyBatteryLowestValue": 5,
    "bodyBatteryAtWakeTime": 71,
}


class FakeGarmin:
    display_name = DISPLAY_NAME

    def __init__(self, sleep=SLEEP, hrv=HRV, stats=STATS):
        self.sleep, self.hrv, self.stats = sleep, hrv, stats

    def get_sleep_data(self, iso_day):
        return self.sleep

    def get_hrv_data(self, iso_day):
        return self.hrv

    def get_stats(self, iso_day):
        return self.stats


def test_without_coordinates_removes_nested_latitude_and_longitude():
    # given
    activity = garmin_activity()

    # when
    cleaned = ingest.without_coordinates(activity)

    # then
    assert "startLatitude" not in cleaned and "endLongitude" not in cleaned
    assert cleaned["summaryDTO"] == {}
    assert cleaned["locationName"] == "Kraków"


def test_activity_row_has_no_coordinates():
    # given
    activity = garmin_activity()

    # when
    row = ingest.activity_row(activity, athlete_id=1, gear=("uuid-grizl", "Grizl", "Canyon"))

    # then
    assert not any("lat" in column or "lon" in column for column in row)
    assert "latitude" not in str(row["source_raw"].obj).lower()
    assert row["source_activity_id"] == "101"
    assert row["gear_name"] == "Grizl"


def test_recovery_row_maps_sleep_hrv_and_stats():
    # when
    row = ingest.recovery_row(1, date(2026, 12, 1), SLEEP, HRV, STATS)

    # then
    assert row["sleep_seconds"] == 26_229
    assert row["sleep_score"] == 74
    assert row["sleep_start"] == datetime(2026, 11, 30, 22, 36, tzinfo=timezone.utc)
    assert row["hrv_overnight_ms"] == 38
    assert row["hrv_status"] == "BALANCED"
    assert row["resting_hr"] == 53
    assert row["body_battery_wake"] == 71
    assert row["stress_avg"] == 26


def test_recovery_row_is_none_for_a_day_without_data():
    # when
    row = ingest.recovery_row(1, date(2026, 12, 1), {}, None, {})

    # then
    assert row is None


def test_recovery_row_survives_null_sleep_scores():
    # given
    sleep = {"dailySleepDTO": {**SLEEP["dailySleepDTO"], "sleepScores": None}}

    # when
    row = ingest.recovery_row(1, date(2026, 12, 1), sleep, HRV, STATS)

    # then
    assert row["sleep_score"] is None


@pytest.fixture
def connection():
    url = os.getenv("TEST_DATABASE_URL")
    if not url:
        pytest.skip("TEST_DATABASE_URL not set — integration tests need an empty Postgres 16")
    with psycopg.connect(url, autocommit=True) as setup:
        setup.execute("DROP SCHEMA public CASCADE; CREATE SCHEMA public")
        for migration in sorted(MIGRATIONS.glob("V*.sql"), key=lambda path: int(path.name[1:].split("__")[0])):
            setup.execute(migration.read_text())
        setup.execute("INSERT INTO athletes (name, garmin_display_name) VALUES ('Test Athlete', %s)", (DISPLAY_NAME,))
    with psycopg.connect(url) as test_connection:
        yield test_connection


def scalar(connection, sql):
    with connection.cursor() as cursor:
        cursor.execute(sql)
        return cursor.fetchone()[0]


def test_ingest_writes_activities_zones_splits_and_recovery(connection):
    # given
    activities = [garmin_activity(101), garmin_activity(102, type_key="lap_swimming", splitSummaries=[])]

    # when
    counts = ingest.ingest(FakeGarmin(), connection, activities, {101: ("uuid-grizl", "Grizl", "Canyon")}, [date(2026, 12, 1)])

    # then
    assert counts["activities"] == 2 and counts["hr_zones"] == 10 and counts["splits"] == 1 and counts["recovery_days"] == 1
    assert scalar(connection, "SELECT s.sport_key FROM activities a JOIN sports s USING (sport_id) WHERE source_activity_id = '102'") == "swimming"
    assert scalar(connection, "SELECT gear_name FROM activities WHERE source_activity_id = '101'") == "Grizl"
    assert scalar(connection, "SELECT hrv_status FROM daily_recovery WHERE date = '2026-12-01'") == "BALANCED"


def test_unknown_activity_type_falls_back_to_other(connection):
    # given
    activities = [garmin_activity(103, type_key="pickleball")]

    # when
    ingest.ingest(FakeGarmin(), connection, activities, {}, [])

    # then
    assert scalar(connection, "SELECT s.sport_key FROM activities a JOIN sports s USING (sport_id)") == "other"


def test_yoga_lands_as_mobility_and_snowboarding_as_winter_sports(connection):
    # given
    activities = [garmin_activity(104, type_key="yoga"), garmin_activity(105, type_key="resort_snowboarding")]

    # when
    ingest.ingest(FakeGarmin(), connection, activities, {}, [])

    # then
    assert scalar(connection, "SELECT s.sport_key FROM activities a JOIN sports s USING (sport_id) WHERE source_activity_id = '104'") == "mobility"
    assert scalar(connection, "SELECT s.sport_key FROM activities a JOIN sports s USING (sport_id) WHERE source_activity_id = '105'") == "winter_sports"


def test_a_second_run_adds_no_rows_and_updates_values(connection):
    # given
    ingest.ingest(FakeGarmin(), connection, [garmin_activity(101)], {}, [date(2026, 12, 1)])

    # when
    ingest.ingest(FakeGarmin(), connection, [garmin_activity(101, activityName="Vistula loop, renamed")], {}, [date(2026, 12, 1)])

    # then
    assert scalar(connection, "SELECT count(*) FROM activities") == 1
    assert scalar(connection, "SELECT count(*) FROM activity_hr_zones") == 5
    assert scalar(connection, "SELECT count(*) FROM daily_recovery") == 1
    assert scalar(connection, "SELECT name FROM activities") == "Vistula loop, renamed"


def test_no_coordinate_reaches_the_database(connection):
    # when
    ingest.ingest(FakeGarmin(), connection, [garmin_activity(101)], {}, [date(2026, 12, 1)])

    # then
    assert scalar(connection, "SELECT count(*) FROM activities WHERE start_lat IS NOT NULL OR end_lon IS NOT NULL") == 0
    assert scalar(connection, "SELECT count(*) FROM activities WHERE source_raw::text ILIKE '%latitude%' OR source_raw::text ILIKE '%longitude%'") == 0


def test_unknown_athlete_stops_the_run(connection):
    # given
    garmin = FakeGarmin()
    garmin.display_name = "someone-else"

    # when / then
    with pytest.raises(SystemExit):
        ingest.ingest(garmin, connection, [garmin_activity(101)], {}, [])
