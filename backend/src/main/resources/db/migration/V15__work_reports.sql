-- Structured report of a technician on an OT (INT-06, ADR-042). The row holds the current state;
-- revision identifies the latest report in the bootstrap snapshot.
CREATE TABLE siyana.work_reports (
    work_order_id uuid NOT NULL REFERENCES siyana.work_orders (id),
    technician_id uuid NOT NULL REFERENCES siyana.users (id),
    diagnosis varchar(4000),
    actions varchar(4000),
    version bigint NOT NULL CHECK (version >= 1),
    revision bigint NOT NULL UNIQUE,
    operation_id uuid NOT NULL,
    observed_at timestamptz NOT NULL,
    received_at timestamptz NOT NULL,
    PRIMARY KEY (work_order_id, technician_id),
    CHECK (diagnosis IS NOT NULL OR actions IS NOT NULL)
);

-- Each accepted revision is both a journal entry and an idempotent receipt.
CREATE TABLE siyana.work_report_operations (
    account_id uuid NOT NULL,
    operation_id uuid NOT NULL,
    device_id uuid NOT NULL,
    work_order_id uuid NOT NULL,
    base_version bigint NOT NULL CHECK (base_version >= 0),
    diagnosis varchar(4000),
    actions varchar(4000),
    observed_at timestamptz NOT NULL,
    received_at timestamptz NOT NULL,
    revision bigint NOT NULL UNIQUE,
    acknowledged_version bigint NOT NULL CHECK (acknowledged_version = base_version + 1),
    PRIMARY KEY (account_id, operation_id),
    FOREIGN KEY (work_order_id, account_id)
        REFERENCES siyana.work_reports (work_order_id, technician_id),
    CHECK (diagnosis IS NOT NULL OR actions IS NOT NULL)
);

CREATE INDEX work_report_operations_account_revision
    ON siyana.work_report_operations (account_id, revision);
