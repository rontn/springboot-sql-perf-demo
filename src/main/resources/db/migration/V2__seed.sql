-- Deterministic synthetic data: the same rows on every machine, so results are comparable.
INSERT INTO customers (id, name, email)
SELECT n, 'Customer ' || n, 'customer' || n || '@example.com'
FROM generate_series(1, 1000) AS n;

INSERT INTO products (id, sku, name)
SELECT n, 'SKU-' || lpad(n::text, 5, '0'), 'Product ' || n
FROM generate_series(1, 500) AS n;

INSERT INTO inventory (id, product_id, quantity_on_hand)
SELECT n, n, (n * 37) % 400
FROM generate_series(1, 500) AS n;

INSERT INTO orders (id, customer_id, status, ordered_at)
SELECT n,
       1 + (n::BIGINT * 7919) % 1000,
       (ARRAY ['PENDING', 'PAID', 'SHIPPED', 'CANCELLED'])[1 + (n * 31 + n / 7) % 4],
       TIMESTAMPTZ '2025-01-01 00:00:00+00' + ((n::BIGINT * 104729) % 525600) * INTERVAL '1 minute'
FROM generate_series(1, ${order_count}) AS n;

-- 1 to 5 lines per order.
INSERT INTO order_items (id, order_id, product_id, quantity, unit_price)
SELECT o.id * 10 + line,
       o.id,
       1 + (o.id * 13 + line * 101) % 500,
       1 + (o.id + line) % 4,
       (5 + (o.id * 13 + line * 101) % 500 * 0.75)::NUMERIC(12, 2)
FROM orders o
CROSS JOIN LATERAL generate_series(1, 1 + (o.id % 5)::INT) AS line;
