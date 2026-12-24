-- Target of the composite key that keeps an OT on its machine's site.
ALTER TABLE siyana.equipment ADD UNIQUE (id, site_id);

-- INT-05 widens the status check with the other states of CDC section 8.
CREATE TABLE siyana.work_orders (
    id uuid PRIMARY KEY,
    site_id uuid NOT NULL REFERENCES siyana.sites (id),
    equipment_id uuid NOT NULL,
    kind varchar(16) NOT NULL CHECK (kind IN ('CORRECTIVE', 'PREVENTIVE')),
    priority varchar(16) NOT NULL CHECK (priority IN ('LOW', 'NORMAL', 'HIGH', 'CRITICAL')),
    due_at timestamptz NOT NULL,
    status varchar(16) NOT NULL DEFAULT 'NEW' CHECK (status IN ('NEW')),
    version bigint NOT NULL DEFAULT 0 CHECK (version >= 0),
    created_by uuid NOT NULL REFERENCES siyana.users (id),
    created_at timestamptz NOT NULL,
    FOREIGN KEY (equipment_id, site_id) REFERENCES siyana.equipment (id, site_id)
);

CREATE INDEX work_orders_site_id_idx ON siyana.work_orders (site_id);

-- New pilot rows must point to a real OT. NOT VALID keeps the G2 rows created before this
-- migration; their notes and receipts reference them, and they fall outside every site scope.
ALTER TABLE siyana.sync_work_order
    ADD FOREIGN KEY (id) REFERENCES siyana.work_orders (id) NOT VALID;
