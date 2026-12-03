-- V6: sports found in the real Garmin history (Dec 2026 dry run), gate confirmations,
-- and per-sport thresholds for TSS (ADR 0007).

-- Mobility counts as zero training load; winter sports count like other leg sports.
INSERT INTO sports (sport_key, name) VALUES
    ('mobility',      'Mobility'),
    ('winter_sports', 'Winter Sports');

INSERT INTO sport_mappings (garmin_type_key, sport_id) VALUES
    ('yoga',                     (SELECT sport_id FROM sports WHERE sport_key = 'mobility')),
    ('breathwork',               (SELECT sport_id FROM sports WHERE sport_key = 'mobility')),
    ('resort_snowboarding',      (SELECT sport_id FROM sports WHERE sport_key = 'winter_sports')),
    ('backcountry_snowboarding', (SELECT sport_id FROM sports WHERE sport_key = 'winter_sports')),
    ('mountaineering',           (SELECT sport_id FROM sports WHERE sport_key = 'walking_hiking'));

-- Re-resolve rows ingested before these mappings existed (they landed as 'other').
UPDATE activities a
SET sport_id = m.sport_id
FROM sport_mappings m
WHERE a.source_type_key = m.garmin_type_key
  AND a.sport_id <> m.sport_id;

-- A gate is PASSED only when the athlete confirms it; detection alone proposes a candidate.
CREATE TABLE gate_confirmations (
    athlete_id   SMALLINT    NOT NULL REFERENCES athletes (athlete_id),
    gate_key     TEXT        NOT NULL,   -- 'S1' … 'B3', as in the engine's gate ladder
    confirmed_on DATE        NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (athlete_id, gate_key)
);

-- One LTHR per sport: cycling and running differ.
ALTER TABLE athletes RENAME COLUMN lthr_bpm TO lthr_run_bpm;
ALTER TABLE athletes ADD COLUMN lthr_bike_bpm SMALLINT;
