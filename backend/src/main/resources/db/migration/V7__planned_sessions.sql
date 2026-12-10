CREATE TABLE planned_sessions (
    session_id     BIGSERIAL PRIMARY KEY,
    athlete_id     SMALLINT NOT NULL REFERENCES athletes (athlete_id),
    date           DATE     NOT NULL,
    position       SMALLINT NOT NULL,

    kind           TEXT     NOT NULL,
    sport          TEXT,                      -- NULL only for a rest day
    duration_s     INTEGER  NOT NULL,
    run_distance_m INTEGER,
    quality_run    BOOLEAN  NOT NULL DEFAULT false,
    title          TEXT,
    description    TEXT,
    steps          JSONB    NOT NULL DEFAULT '[]',

    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),

    UNIQUE (athlete_id, date, position)
);
