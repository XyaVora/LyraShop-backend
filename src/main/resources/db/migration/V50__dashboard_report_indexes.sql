CREATE INDEX idx_orders_report_payment ON orders (payment_status, paid_at, created_at);
CREATE INDEX idx_orders_report_created ON orders (created_at, id);
