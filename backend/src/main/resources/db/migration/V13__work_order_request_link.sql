-- Target of the composite key that keeps an OT on the site and the machine of its DI.
ALTER TABLE siyana.intervention_requests ADD UNIQUE (id, site_id, equipment_id);

-- An accepted DI may lead to several OT (CDC section 8); an OT without DI keeps NULL, which the
-- composite key does not check. Only a corrective OT answers a DI (ADR-041).
ALTER TABLE siyana.work_orders
    ADD COLUMN request_id uuid,
    ADD FOREIGN KEY (request_id, site_id, equipment_id)
        REFERENCES siyana.intervention_requests (id, site_id, equipment_id),
    ADD CONSTRAINT work_orders_request_kind_check
        CHECK (request_id IS NULL OR kind = 'CORRECTIVE');

CREATE INDEX work_orders_request_id_idx ON siyana.work_orders (request_id);
