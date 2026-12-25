-- A DI keeps its machine's site through the composite key, like an OT (ADR-033). The checks make
-- the stop time and the decision columns consistent with the declared stop and the status.
CREATE TABLE siyana.intervention_requests (
    id uuid PRIMARY KEY,
    site_id uuid NOT NULL REFERENCES siyana.sites (id),
    equipment_id uuid NOT NULL,
    symptom varchar(1000) NOT NULL CHECK (symptom <> '' AND symptom = btrim(symptom)),
    severity varchar(16) NOT NULL CHECK (severity IN ('LOW', 'NORMAL', 'HIGH', 'CRITICAL')),
    machine_stopped boolean NOT NULL,
    stopped_at timestamptz,
    status varchar(16) NOT NULL DEFAULT 'SUBMITTED'
        CHECK (status IN ('SUBMITTED', 'ACCEPTED', 'REJECTED')),
    requested_by uuid NOT NULL REFERENCES siyana.users (id),
    requested_at timestamptz NOT NULL,
    decided_by uuid REFERENCES siyana.users (id),
    decided_at timestamptz,
    decision_reason varchar(1000)
        CHECK (decision_reason <> '' AND decision_reason = btrim(decision_reason)),
    version bigint NOT NULL DEFAULT 0 CHECK (version >= 0),
    FOREIGN KEY (equipment_id, site_id) REFERENCES siyana.equipment (id, site_id),
    CHECK (machine_stopped = (stopped_at IS NOT NULL)),
    CHECK (
        (status = 'SUBMITTED') = (decided_by IS NULL)
        AND (status = 'SUBMITTED') = (decided_at IS NULL)
        AND (status = 'SUBMITTED') = (decision_reason IS NULL)
    )
);

CREATE INDEX intervention_requests_site_status_idx
    ON siyana.intervention_requests (site_id, status);
CREATE INDEX intervention_requests_requested_by_idx
    ON siyana.intervention_requests (requested_by);
