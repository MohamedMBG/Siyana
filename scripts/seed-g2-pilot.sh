#!/usr/bin/env bash
# Load one fictional account and work order into the dedicated local test stack.
set -euo pipefail

: "${G2_PILOT_PASSWORD:?Set a disposable pilot password, never a real account password}"
if [[ ! "$G2_PILOT_PASSWORD" =~ ^[A-Za-z0-9_-]{16,72}$ ]]; then
  printf 'Use 16–72 letters, digits, underscores or hyphens.\n' >&2
  exit 1
fi

docker compose -p siyana-g2-pilot exec -T -e G2_PILOT_PASSWORD db \
  psql --no-psqlrc --set=ON_ERROR_STOP=1 -U siyana -d siyana <<'SQL'
\getenv fixture_password G2_PILOT_PASSWORD
BEGIN;
CREATE EXTENSION IF NOT EXISTS pgcrypto;
INSERT INTO siyana.users (id, email, password_hash)
VALUES ('23000000-0000-4000-8000-000000000001', 'technicien.g2@example.invalid',
        crypt(:'fixture_password', gen_salt('bf', 10)))
ON CONFLICT (id) DO NOTHING;

INSERT INTO siyana.sync_work_order (id, account_id, equipment_id, equipment_name)
VALUES ('23000000-0000-4000-8000-000000000002',
        '23000000-0000-4000-8000-000000000001',
        '23000000-0000-4000-8000-000000000003', 'Pompe fictive G2')
ON CONFLICT (id) DO NOTHING;
COMMIT;
SQL
