CREATE TABLE garmin_syncs (
    sync_id     BIGSERIAL PRIMARY KEY,
    started_at  TIMESTAMPTZ NOT NULL,
    finished_at TIMESTAMPTZ NOT NULL,
    failure     TEXT                      -- NULL for a successful sync
);
