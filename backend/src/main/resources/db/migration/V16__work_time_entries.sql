CREATE TABLE siyana.work_time_entries (
    account_id uuid NOT NULL REFERENCES siyana.users (id),
    entry_id uuid NOT NULL,
    work_order_id uuid NOT NULL REFERENCES siyana.work_orders (id),
    operation_id uuid NOT NULL,
    device_id uuid NOT NULL,
    started_at timestamptz NOT NULL,
    ended_at timestamptz NOT NULL,
    duration_minutes integer NOT NULL CHECK (duration_minutes >= 0),
    observed_at timestamptz NOT NULL,
    received_at timestamptz NOT NULL,
    revision bigint NOT NULL UNIQUE CHECK (revision > 0),
    PRIMARY KEY (account_id, entry_id),
    UNIQUE (account_id, operation_id),
    CHECK (ended_at - started_at = duration_minutes * INTERVAL '1 minute')
);

CREATE INDEX work_time_entries_account_start
    ON siyana.work_time_entries (account_id, started_at);
