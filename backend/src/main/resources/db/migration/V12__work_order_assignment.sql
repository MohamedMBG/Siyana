-- States reachable through INT-04 and INT-05 at G3 (ADR-038). INT-06 and INT-07 add the finished
-- and closed states with their own transitions.
ALTER TABLE siyana.work_orders
    DROP CONSTRAINT work_orders_status_check,
    ADD CONSTRAINT work_orders_status_check
        CHECK (status IN ('NEW', 'PLANNED', 'IN_PROGRESS', 'WAITING_PART', 'CANCELLED')),
    ADD COLUMN assignee_id uuid REFERENCES siyana.users (id),
    ADD COLUMN planned_at timestamptz,
    -- An OT is planned when both the technician and the date are set (CDC section 8).
    ADD CONSTRAINT work_orders_planning_check CHECK ((assignee_id IS NULL) = (planned_at IS NULL)),
    ADD CONSTRAINT work_orders_assignee_check
        CHECK (CASE status
                   WHEN 'NEW' THEN assignee_id IS NULL
                   WHEN 'CANCELLED' THEN true
                   ELSE assignee_id IS NOT NULL
               END);
