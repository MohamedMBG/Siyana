CREATE TABLE siyana.sites (
    id uuid PRIMARY KEY,
    code varchar(32) NOT NULL UNIQUE CHECK (code <> '' AND code = btrim(code)),
    name varchar(160) NOT NULL CHECK (name <> '' AND name = btrim(name))
);

CREATE TABLE siyana.production_lines (
    id uuid PRIMARY KEY,
    site_id uuid NOT NULL REFERENCES siyana.sites (id),
    code varchar(32) NOT NULL UNIQUE CHECK (code <> '' AND code = btrim(code)),
    name varchar(160) NOT NULL CHECK (name <> '' AND name = btrim(name)),
    UNIQUE (id, site_id)
);

CREATE INDEX production_lines_site_id_idx ON siyana.production_lines (site_id);

CREATE TABLE siyana.user_sites (
    user_id uuid NOT NULL REFERENCES siyana.users (id),
    site_id uuid NOT NULL REFERENCES siyana.sites (id),
    PRIMARY KEY (user_id, site_id)
);

CREATE INDEX user_sites_site_id_idx ON siyana.user_sites (site_id);

-- The composite key makes the database refuse a machine on a line of another site.
CREATE TABLE siyana.equipment (
    id uuid PRIMARY KEY,
    site_id uuid NOT NULL REFERENCES siyana.sites (id),
    line_id uuid NOT NULL,
    FOREIGN KEY (line_id, site_id) REFERENCES siyana.production_lines (id, site_id)
);

CREATE INDEX equipment_site_id_idx ON siyana.equipment (site_id);
