CREATE TABLE orders (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    customer_id BIGINT         NOT NULL,
    weight_kg   NUMERIC(10, 2) NOT NULL,
    volume_m3   NUMERIC(8, 3)  NOT NULL,
    status      VARCHAR(20)    NOT NULL,
    notes       VARCHAR(500),
    created_at  TIMESTAMPTZ    NOT NULL,
    updated_at  TIMESTAMPTZ    NOT NULL,
    version     BIGINT         NOT NULL DEFAULT 0,

    CONSTRAINT fk_orders_customer FOREIGN KEY (customer_id) REFERENCES customers (id),
    CONSTRAINT ck_orders_weight_positive CHECK (weight_kg > 0),
    CONSTRAINT ck_orders_volume_positive CHECK (volume_m3 > 0),
    CONSTRAINT ck_orders_status CHECK (status IN ('PENDING', 'ASSIGNED', 'DELIVERED', 'CANCELED')),
    CONSTRAINT ck_orders_notes_not_blank CHECK (notes IS NULL OR btrim(notes) <> '')
);

CREATE INDEX ix_orders_customer_id ON orders (customer_id);
CREATE INDEX ix_orders_status ON orders (status);
