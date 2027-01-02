ALTER TABLE siyana.preventive_plans
    ADD UNIQUE (id, equipment_id, site_id);

CREATE INDEX preventive_plans_due_idx ON siyana.preventive_plans (next_due_date, id)
    WHERE active AND next_due_date IS NOT NULL;

ALTER TABLE siyana.work_orders
    ADD COLUMN preventive_plan_id uuid,
    ADD UNIQUE (id, preventive_plan_id),
    ADD FOREIGN KEY (preventive_plan_id, equipment_id, site_id)
        REFERENCES siyana.preventive_plans (id, equipment_id, site_id),
    ADD CONSTRAINT work_orders_preventive_plan_check
        CHECK (preventive_plan_id IS NULL OR (kind = 'PREVENTIVE' AND request_id IS NULL));

CREATE INDEX work_orders_preventive_plan_idx
    ON siyana.work_orders (preventive_plan_id, equipment_id, site_id)
    WHERE preventive_plan_id IS NOT NULL;

CREATE UNIQUE INDEX work_orders_open_preventive_plan_idx
    ON siyana.work_orders (preventive_plan_id)
    WHERE preventive_plan_id IS NOT NULL AND status NOT IN ('CANCELLED', 'CLOSED');

CREATE TABLE siyana.preventive_occurrences (
    plan_id uuid NOT NULL REFERENCES siyana.preventive_plans (id),
    due_date date NOT NULL CHECK (due_date BETWEEN DATE '0001-01-01' AND DATE '9999-12-31'),
    work_order_id uuid NOT NULL,
    PRIMARY KEY (plan_id, due_date),
    FOREIGN KEY (work_order_id, plan_id) REFERENCES siyana.work_orders (id, preventive_plan_id)
);

CREATE INDEX preventive_occurrences_order_idx
    ON siyana.preventive_occurrences (work_order_id, due_date);
