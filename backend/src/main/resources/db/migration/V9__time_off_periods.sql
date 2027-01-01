CREATE TABLE time_off_periods (
    period_id  BIGSERIAL PRIMARY KEY,
    athlete_id SMALLINT NOT NULL REFERENCES athletes (athlete_id),
    type       TEXT     NOT NULL,
    first_day  DATE     NOT NULL,
    last_day   DATE,
    note       TEXT,

    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),

    CHECK (last_day >= first_day)
);
