CREATE TABLE customers (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name       VARCHAR(120)  NOT NULL,
    address    VARCHAR(255)  NOT NULL,
    latitude   NUMERIC(8, 6) NOT NULL,
    longitude  NUMERIC(9, 6) NOT NULL,
    active     BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ   NOT NULL,
    updated_at TIMESTAMPTZ   NOT NULL,

    CONSTRAINT ck_customers_name_not_blank CHECK (btrim(name) <> ''),
    CONSTRAINT ck_customers_address_not_blank CHECK (btrim(address) <> ''),
    CONSTRAINT ck_customers_latitude_range CHECK (latitude BETWEEN -90 AND 90),
    CONSTRAINT ck_customers_longitude_range CHECK (longitude BETWEEN -180 AND 180)
);
