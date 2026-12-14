CREATE TABLE siyana.users (
    id uuid PRIMARY KEY,
    email varchar(254) NOT NULL UNIQUE CHECK (email = lower(email)),
    password_hash varchar(60) NOT NULL,
    enabled boolean NOT NULL DEFAULT true
);

CREATE TABLE siyana.refresh_sessions (
    id uuid PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES siyana.users(id),
    client varchar(6) NOT NULL CHECK (client IN ('web', 'mobile')),
    access_hash char(64) NOT NULL UNIQUE,
    refresh_hash char(64) NOT NULL UNIQUE,
    access_until timestamptz NOT NULL,
    refresh_until timestamptz NOT NULL,
    revoked boolean NOT NULL DEFAULT false
);

CREATE INDEX refresh_sessions_user_id_idx ON siyana.refresh_sessions(user_id);
