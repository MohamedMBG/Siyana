CREATE TABLE siyana.roles (
    code varchar(32) PRIMARY KEY
);

INSERT INTO siyana.roles (code) VALUES
    ('ADMIN'),
    ('MAINTENANCE_MANAGER'),
    ('TECHNICIAN'),
    ('OPERATOR'),
    ('STOREKEEPER'),
    ('MANAGEMENT');

CREATE TABLE siyana.user_roles (
    user_id uuid NOT NULL REFERENCES siyana.users (id),
    role varchar(32) NOT NULL REFERENCES siyana.roles (code),
    PRIMARY KEY (user_id, role)
);

CREATE INDEX user_roles_role_idx ON siyana.user_roles (role);
