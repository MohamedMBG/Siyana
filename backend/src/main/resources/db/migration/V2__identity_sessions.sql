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
    previous_refresh_hash char(64) UNIQUE,
    refresh_until timestamptz NOT NULL,
    revoked boolean NOT NULL DEFAULT false
);

CREATE INDEX refresh_sessions_user_id_idx ON siyana.refresh_sessions(user_id);

CREATE TABLE siyana.session_refresh_tokens (
    token_hash char(64) PRIMARY KEY,
    session_id uuid NOT NULL REFERENCES siyana.refresh_sessions(id) ON DELETE CASCADE
);

CREATE INDEX session_refresh_tokens_session_id_idx ON siyana.session_refresh_tokens(session_id);

CREATE TABLE siyana.login_attempts (
    bucket varchar(64) PRIMARY KEY,
    attempts integer NOT NULL CHECK (attempts > 0),
    expires_at timestamptz NOT NULL
);

CREATE INDEX login_attempts_expires_at_idx ON siyana.login_attempts(expires_at);
