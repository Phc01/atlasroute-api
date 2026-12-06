CREATE TABLE drivers (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id        BIGINT       NOT NULL,
    name           VARCHAR(120) NOT NULL,
    license_number VARCHAR(11)  NOT NULL,
    active         BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ  NOT NULL,
    updated_at     TIMESTAMPTZ  NOT NULL,

    CONSTRAINT fk_drivers_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT uk_drivers_user UNIQUE (user_id),
    CONSTRAINT uk_drivers_license_number UNIQUE (license_number),
    CONSTRAINT ck_drivers_license_number_format CHECK (license_number ~ '^[0-9]{11}$'),
    CONSTRAINT ck_drivers_name_not_blank CHECK (btrim(name) <> '')
);
