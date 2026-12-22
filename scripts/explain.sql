\echo '--- page of orders by status'
EXPLAIN (ANALYZE, BUFFERS)
SELECT o.id, o.ordered_at, c.name
FROM orders o JOIN customers c ON c.id = o.customer_id
WHERE o.status = 'PAID'
ORDER BY o.ordered_at DESC, o.id DESC
LIMIT 50;

\echo '--- lines of one order'
EXPLAIN (ANALYZE, BUFFERS)
SELECT * FROM order_items WHERE order_id = 1234;

-- Deep page: OFFSET produces and throws away every skipped row, keyset starts at the right place.
\echo '--- page 200 with OFFSET'
EXPLAIN (ANALYZE, BUFFERS)
SELECT id, ordered_at FROM orders
WHERE status = 'PAID'
ORDER BY ordered_at DESC, id DESC
LIMIT 50 OFFSET 10000;

SELECT ordered_at AS last_ordered_at, id AS last_id FROM orders
WHERE status = 'PAID'
ORDER BY ordered_at DESC, id DESC
LIMIT 1 OFFSET 9999 \gset

\echo '--- the same page with keyset pagination'
EXPLAIN (ANALYZE, BUFFERS)
SELECT id, ordered_at FROM orders
WHERE status = 'PAID' AND (ordered_at, id) < (:'last_ordered_at', :last_id)
ORDER BY ordered_at DESC, id DESC
LIMIT 50;

\echo '--- the total behind every page number'
EXPLAIN (ANALYZE, BUFFERS)
SELECT count(*) FROM orders WHERE status = 'PAID';
