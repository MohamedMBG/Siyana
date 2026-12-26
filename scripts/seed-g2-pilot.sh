#!/usr/bin/env bash
# Load one fictional technician, site, machine and work order into the dedicated local pilot database.
set -euo pipefail

: "${G2_PILOT_PASSWORD:?Set a disposable pilot password, never a real account password}"
if [[ ! "$G2_PILOT_PASSWORD" =~ ^[A-Za-z0-9_-]{16,72}$ ]]; then
  printf 'Use 16–72 letters, digits, underscores or hyphens.\n' >&2
  exit 1
fi

docker exec -i --env G2_PILOT_PASSWORD siyana-g2-pilot-db \
  psql --no-psqlrc --set=ON_ERROR_STOP=1 -U siyana -d siyana <<'SQL'
\getenv fixture_password G2_PILOT_PASSWORD
BEGIN;
CREATE EXTENSION IF NOT EXISTS pgcrypto;
INSERT INTO siyana.users (id, email, password_hash)
VALUES ('23000000-0000-4000-8000-000000000001', 'technicien.g2@example.invalid',
        crypt(:'fixture_password', gen_salt('bf', 10)))
ON CONFLICT (id) DO NOTHING;

INSERT INTO siyana.user_roles (user_id, role)
VALUES ('23000000-0000-4000-8000-000000000001', 'TECHNICIAN')
ON CONFLICT DO NOTHING;

INSERT INTO siyana.sites (id, code, name)
VALUES ('23000000-0000-4000-8000-000000000004', 'G2', 'Site fictif G2')
ON CONFLICT (id) DO NOTHING;

INSERT INTO siyana.production_lines (id, site_id, code, name)
VALUES ('23000000-0000-4000-8000-000000000005', '23000000-0000-4000-8000-000000000004',
        'G2-L1', 'Ligne fictive G2')
ON CONFLICT (id) DO NOTHING;

INSERT INTO siyana.equipment
    (id, site_id, line_id, code, name, model, serial_number, criticality, state, location)
VALUES ('23000000-0000-4000-8000-000000000003', '23000000-0000-4000-8000-000000000004',
        '23000000-0000-4000-8000-000000000005', 'G2-PMP-01', 'Pompe fictive G2',
        'Modèle fictif', 'SN-FICTIF-G2', 'MEDIUM', 'IN_SERVICE', 'Atelier fictif G2')
ON CONFLICT (id) DO NOTHING;

INSERT INTO siyana.user_sites (user_id, site_id)
VALUES ('23000000-0000-4000-8000-000000000001', '23000000-0000-4000-8000-000000000004')
ON CONFLICT DO NOTHING;

-- The pilot has no manager account, so the fictional technician is recorded as the author. The OT
-- is planned for that technician, as only planned or started OTs reach the round; a still new OT
-- of an existing pilot database is planned the same way.
INSERT INTO siyana.work_orders (id, site_id, equipment_id, kind, priority, due_at, status,
                                assignee_id, planned_at, version, created_by, created_at)
VALUES ('23000000-0000-4000-8000-000000000002', '23000000-0000-4000-8000-000000000004',
        '23000000-0000-4000-8000-000000000003', 'CORRECTIVE', 'NORMAL',
        now() + interval '7 days', 'PLANNED', '23000000-0000-4000-8000-000000000001',
        now(), 1, '23000000-0000-4000-8000-000000000001', now())
ON CONFLICT (id) DO UPDATE
    SET status = excluded.status, assignee_id = excluded.assignee_id,
        planned_at = excluded.planned_at, version = siyana.work_orders.version + 1
    WHERE siyana.work_orders.status = 'NEW';

INSERT INTO siyana.sync_work_order (id, account_id, equipment_id, equipment_name)
VALUES ('23000000-0000-4000-8000-000000000002',
        '23000000-0000-4000-8000-000000000001',
        '23000000-0000-4000-8000-000000000003', 'Pompe fictive G2')
ON CONFLICT (id) DO NOTHING;
COMMIT;
SQL
