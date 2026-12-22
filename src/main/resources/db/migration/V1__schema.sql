-- Primary keys and unique constraints only. PostgreSQL does not index foreign keys on its own,
-- which is exactly the gap V3 closes.
CREATE TABLE customers (
    id    BIGINT PRIMARY KEY,
    name  VARCHAR(120) NOT NULL,
    email VARCHAR(200) NOT NULL UNIQUE
);

CREATE TABLE products (
    id   BIGINT PRIMARY KEY,
    sku  VARCHAR(32)  NOT NULL UNIQUE,
    name VARCHAR(120) NOT NULL
);

CREATE TABLE inventory (
    id               BIGINT PRIMARY KEY,
    product_id       BIGINT NOT NULL UNIQUE REFERENCES products (id),
    quantity_on_hand INT    NOT NULL CHECK (quantity_on_hand >= 0)
);

CREATE TABLE orders (
    id          BIGINT PRIMARY KEY,
    customer_id BIGINT      NOT NULL REFERENCES customers (id),
    status      VARCHAR(16) NOT NULL,
    ordered_at  TIMESTAMPTZ NOT NULL
);

CREATE TABLE order_items (
    id         BIGINT PRIMARY KEY,
    order_id   BIGINT         NOT NULL REFERENCES orders (id),
    product_id BIGINT         NOT NULL REFERENCES products (id),
    quantity   INT            NOT NULL CHECK (quantity > 0),
    unit_price NUMERIC(12, 2) NOT NULL CHECK (unit_price >= 0)
);
