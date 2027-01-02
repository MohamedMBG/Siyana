CREATE TABLE siyana.preventive_plans (
    id uuid PRIMARY KEY,
    equipment_id uuid NOT NULL,
    site_id uuid NOT NULL,
    frequency_days integer NOT NULL CHECK (frequency_days > 0),
    anchor_date date NOT NULL CHECK (anchor_date BETWEEN DATE '0001-01-01' AND DATE '9999-12-31'),
    next_due_date date CHECK (
        next_due_date BETWEEN anchor_date AND DATE '9999-12-31'
        AND (next_due_date - anchor_date) % NULLIF(frequency_days, 0) = 0
    ),
    active boolean NOT NULL DEFAULT true,
    version bigint NOT NULL DEFAULT 0 CHECK (version >= 0),
    created_by uuid NOT NULL REFERENCES siyana.users (id),
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    FOREIGN KEY (equipment_id, site_id) REFERENCES siyana.equipment (id, site_id)
);

CREATE INDEX preventive_plans_site_idx ON siyana.preventive_plans (site_id, id);
CREATE INDEX preventive_plans_equipment_idx ON siyana.preventive_plans (equipment_id, site_id);

CREATE TABLE siyana.checklist_items (
    plan_id uuid NOT NULL REFERENCES siyana.preventive_plans (id),
    position integer NOT NULL CHECK (position BETWEEN 1 AND 100),
    label varchar(160) NOT NULL CHECK (label = btrim(label) AND char_length(label) > 0),
    PRIMARY KEY (plan_id, position)
);
