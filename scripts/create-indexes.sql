CREATE INDEX IF NOT EXISTS idx_orders_status_ordered_at ON orders (status, ordered_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS idx_order_items_order_id ON order_items (order_id);
ANALYZE;
