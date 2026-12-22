-- Benchmark "before" state. Re-apply with create-indexes.sql.
DROP INDEX IF EXISTS idx_orders_status_ordered_at;
DROP INDEX IF EXISTS idx_order_items_order_id;
ANALYZE;
