-- Devices registered by each account before a first load (SYN-01, ADR-039). The same device id
-- registered by two accounts gives two rows. Listing and revocation come with SOC-06.
CREATE TABLE siyana.sync_devices (
    account_id uuid NOT NULL REFERENCES siyana.users (id),
    device_id uuid NOT NULL,
    registered_at timestamptz NOT NULL,
    last_registered_at timestamptz NOT NULL,
    PRIMARY KEY (account_id, device_id)
);
