CREATE TABLE siyana.failure_episodes (
    id uuid PRIMARY KEY,
    equipment_id uuid NOT NULL,
    site_id uuid NOT NULL,
    started_at timestamptz NOT NULL,
    validated_by uuid NOT NULL REFERENCES siyana.users (id),
    validated_at timestamptz NOT NULL,
    restored_at timestamptz,
    restored_by uuid REFERENCES siyana.users (id),
    version bigint NOT NULL DEFAULT 0 CHECK (version >= 0),
    UNIQUE (id, site_id, equipment_id),
    FOREIGN KEY (equipment_id, site_id) REFERENCES siyana.equipment (id, site_id),
    CHECK ((restored_at IS NULL) = (restored_by IS NULL)),
    CHECK (restored_at IS NULL OR restored_at >= started_at)
);

CREATE UNIQUE INDEX failure_episodes_open_idx ON siyana.failure_episodes (equipment_id)
    WHERE restored_at IS NULL;
CREATE INDEX failure_episodes_site_equipment_idx
    ON siyana.failure_episodes (site_id, equipment_id, id);

ALTER TABLE siyana.intervention_requests
    ADD COLUMN failure_episode_id uuid,
    ADD FOREIGN KEY (failure_episode_id, site_id, equipment_id)
        REFERENCES siyana.failure_episodes (id, site_id, equipment_id),
    ADD CHECK (failure_episode_id IS NULL OR status = 'ACCEPTED');

CREATE INDEX intervention_requests_failure_episode_idx
    ON siyana.intervention_requests (failure_episode_id) WHERE failure_episode_id IS NOT NULL;
