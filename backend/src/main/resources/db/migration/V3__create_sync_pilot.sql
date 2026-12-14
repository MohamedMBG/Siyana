CREATE TABLE siyana.sync_clock (
    singleton boolean PRIMARY KEY CHECK (singleton),
    revision bigint NOT NULL CHECK (revision >= 0)
);

INSERT INTO siyana.sync_clock VALUES (true, 0);

CREATE TABLE siyana.sync_work_order (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL REFERENCES siyana.users (id),
    equipment_id uuid NOT NULL,
    equipment_name varchar(160) NOT NULL,
    version bigint NOT NULL DEFAULT 0 CHECK (version >= 0)
);

CREATE TABLE siyana.sync_report (
    revision bigint PRIMARY KEY,
    account_id uuid NOT NULL REFERENCES siyana.users (id),
    device_id uuid NOT NULL,
    operation_id uuid NOT NULL,
    work_order_id uuid NOT NULL REFERENCES siyana.sync_work_order (id),
    base_version bigint NOT NULL,
    narrative varchar(4000) NOT NULL,
    UNIQUE (account_id, operation_id)
);

CREATE INDEX sync_report_account_revision ON siyana.sync_report (account_id, revision);
