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
    renewed_from char(64),
    renewed_at timestamptz,
    refresh_until timestamptz NOT NULL,
    revoked boolean NOT NULL DEFAULT false,
    CHECK ((renewed_from IS NULL) = (renewed_at IS NULL))
);

CREATE INDEX refresh_sessions_user_id_idx ON siyana.refresh_sessions(user_id);

CREATE TABLE siyana.session_refresh_tokens (
    token_hash char(64) PRIMARY KEY,
    session_id uuid NOT NULL REFERENCES siyana.refresh_sessions(id) ON DELETE CASCADE,
    access_hash char(64) NOT NULL UNIQUE,
    presented_hash char(64),
    UNIQUE (session_id, token_hash),
    FOREIGN KEY (session_id, presented_hash)
        REFERENCES siyana.session_refresh_tokens(session_id, token_hash)
);

ALTER TABLE siyana.refresh_sessions
    ADD FOREIGN KEY (id, renewed_from)
        REFERENCES siyana.session_refresh_tokens(session_id, token_hash);

CREATE TABLE siyana.login_attempts (
    bucket varchar(64) PRIMARY KEY,
    attempts integer NOT NULL CHECK (attempts > 0),
    expires_at timestamptz NOT NULL
);

CREATE INDEX login_attempts_expires_at_idx ON siyana.login_attempts(expires_at);
