ALTER TABLE orders
    ADD COLUMN delivery_failure_count INT NOT NULL DEFAULT 0,
    ADD COLUMN delivery_failure_reason VARCHAR(400) NULL,
    ADD COLUMN delivery_failed_at DATETIME(6) NULL,
    ADD COLUMN return_to_shop_reason VARCHAR(400) NULL,
    ADD COLUMN return_to_shop_started_at DATETIME(6) NULL,
    ADD COLUMN returned_to_shop_at DATETIME(6) NULL,
    ADD CONSTRAINT chk_orders_delivery_failure_count CHECK (delivery_failure_count >= 0);

ALTER TABLE orders DROP CHECK chk_orders_status;
ALTER TABLE orders ADD CONSTRAINT chk_orders_status CHECK (status IN (
    'PENDING', 'CONFIRMED', 'PROCESSING', 'SHIPPING', 'DELIVERED', 'CANCELLED',
    'DELIVERY_FAILED', 'RETURNING_TO_SHOP', 'RETURNED_TO_SHOP'
));
