-- Machine record of EQ-01 (ADR-036). Columns are added nullable, rows of existing pilot databases
-- are filled with deterministic values, then the mandatory columns become NOT NULL.
ALTER TABLE siyana.equipment
    ADD COLUMN code varchar(32) CHECK (code <> '' AND code = btrim(code)),
    ADD COLUMN name varchar(160) CHECK (name <> '' AND name = btrim(name)),
    ADD COLUMN model varchar(160) CHECK (model <> '' AND model = btrim(model)),
    ADD COLUMN serial_number varchar(64)
        CHECK (serial_number <> '' AND serial_number = btrim(serial_number)),
    ADD COLUMN criticality varchar(16) CHECK (criticality IN ('HIGH', 'MEDIUM', 'LOW')),
    ADD COLUMN state varchar(16) CHECK (state IN ('IN_SERVICE', 'OUT_OF_SERVICE')),
    ADD COLUMN location varchar(160) CHECK (location <> '' AND location = btrim(location)),
    ADD COLUMN version bigint NOT NULL DEFAULT 0 CHECK (version >= 0);

-- The code is the identifier without hyphens (32 hexadecimal digits, unique like the id). The name
-- is the one the synchronisation already shows (the smallest pilot name), and the location is the
-- name of the line.
UPDATE siyana.equipment AS e
SET code = upper(replace(CAST(e.id AS text), '-', '')),
    name = coalesce(
        (SELECT nullif(btrim(min(w.equipment_name)), '')
         FROM siyana.sync_work_order AS w WHERE w.equipment_id = e.id),
        upper(replace(CAST(e.id AS text), '-', ''))),
    criticality = 'MEDIUM',
    state = 'IN_SERVICE',
    location = l.name
FROM siyana.production_lines AS l
WHERE l.id = e.line_id;

ALTER TABLE siyana.equipment
    ALTER COLUMN code SET NOT NULL,
    ALTER COLUMN name SET NOT NULL,
    ALTER COLUMN criticality SET NOT NULL,
    ALTER COLUMN state SET NOT NULL,
    ALTER COLUMN location SET NOT NULL;

-- One business code per company, whatever the letter case.
CREATE UNIQUE INDEX equipment_code_key ON siyana.equipment (upper(code));
