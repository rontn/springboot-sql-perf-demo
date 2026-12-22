-- Filter column first, then the sort columns in the sort direction: the page can be read
-- straight off the index and the scan stops after LIMIT rows.
CREATE INDEX idx_orders_status_ordered_at ON orders (status, ordered_at DESC, id DESC);

-- Foreign key lookup used when loading the lines of an order.
CREATE INDEX idx_order_items_order_id ON order_items (order_id);

ANALYZE;
