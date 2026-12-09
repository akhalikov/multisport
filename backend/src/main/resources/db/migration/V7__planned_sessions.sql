-- V7: planned sessions, written a week at a time by the coach (ADR 0015).
--
-- One row per session; a day can hold several (position orders them).
-- kind is an engine SessionKind and sport an engine Sport, by name.
-- steps is the structured workout in a Garmin-compatible shape, with zone targets only.

CREATE TABLE planned_sessions (
    session_id     BIGSERIAL PRIMARY KEY,
    athlete_id     SMALLINT NOT NULL REFERENCES athletes (athlete_id),
    date           DATE     NOT NULL,
    position       SMALLINT NOT NULL,

    kind           TEXT     NOT NULL,
    sport          TEXT,                      -- NULL only for a rest day
    duration_s     INTEGER  NOT NULL,         -- planned duration, seconds (SI, like activities)
    run_distance_m INTEGER,                   -- the run part, metres
    quality_run    BOOLEAN  NOT NULL DEFAULT false,
    title          TEXT,
    description    TEXT,
    steps          JSONB    NOT NULL DEFAULT '[]',

    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),

    UNIQUE (athlete_id, date, position)
);
