CREATE TABLE siyana.audit_events (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    occurred_at timestamptz NOT NULL,
    actor_id uuid NOT NULL REFERENCES siyana.users (id),
    action varchar(64) NOT NULL CHECK (action <> ''),
    resource_type varchar(64) NOT NULL CHECK (resource_type <> ''),
    resource_id uuid NOT NULL,
    details jsonb NOT NULL CHECK (jsonb_typeof(details) = 'object')
);

CREATE INDEX audit_events_resource_idx ON siyana.audit_events (resource_type, resource_id, id);

-- The trail is append-only whatever the write path: corrections are new events.
CREATE FUNCTION siyana.reject_audit_event_change() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'audit_events is append-only: % is not allowed', TG_OP;
END;
$$;

CREATE TRIGGER audit_events_append_only
    BEFORE UPDATE OR DELETE ON siyana.audit_events
    FOR EACH ROW EXECUTE FUNCTION siyana.reject_audit_event_change();

CREATE TRIGGER audit_events_no_truncate
    BEFORE TRUNCATE ON siyana.audit_events
    FOR EACH STATEMENT EXECUTE FUNCTION siyana.reject_audit_event_change();
