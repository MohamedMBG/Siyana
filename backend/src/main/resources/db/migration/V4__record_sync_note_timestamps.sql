ALTER TABLE siyana.sync_report
    ADD COLUMN observed_at timestamptz,
    ADD COLUMN received_at timestamptz,
    ADD COLUMN acknowledged_version bigint,
    ADD CHECK ((observed_at IS NULL) = (received_at IS NULL));

UPDATE siyana.sync_report
SET acknowledged_version = base_version + 1;

ALTER TABLE siyana.sync_report
    ALTER COLUMN acknowledged_version SET NOT NULL;
