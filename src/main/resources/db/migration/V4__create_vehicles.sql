CREATE TABLE vehicles (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    plate              VARCHAR(7)     NOT NULL,
    weight_capacity_kg NUMERIC(10, 2) NOT NULL,
    volume_capacity_m3 NUMERIC(8, 3)  NOT NULL,
    active             BOOLEAN        NOT NULL DEFAULT TRUE,
    created_at         TIMESTAMPTZ    NOT NULL,
    updated_at         TIMESTAMPTZ    NOT NULL,

    CONSTRAINT uk_vehicles_plate UNIQUE (plate),
    CONSTRAINT ck_vehicles_plate_format CHECK (plate ~ '^[A-Z]{3}[0-9][A-Z0-9][0-9]{2}$'),
    CONSTRAINT ck_vehicles_weight_capacity_positive CHECK (weight_capacity_kg > 0),
    CONSTRAINT ck_vehicles_volume_capacity_positive CHECK (volume_capacity_m3 > 0)
);
