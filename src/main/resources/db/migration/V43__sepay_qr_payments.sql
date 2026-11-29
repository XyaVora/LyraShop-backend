ALTER TABLE orders DROP CHECK chk_orders_payment_method;
ALTER TABLE orders ADD CONSTRAINT chk_orders_payment_method
    CHECK (payment_method IN ('COD', 'VNPAY', 'SEPAY'));

CREATE TABLE sepay_payment_requests (
    order_id BINARY(16) NOT NULL,
    payment_code VARCHAR(24) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    amount DECIMAL(12,2) NOT NULL,
    bank_code VARCHAR(30) NOT NULL,
    account_number VARCHAR(40) NOT NULL,
    account_name VARCHAR(120) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT pk_sepay_payment_requests PRIMARY KEY (order_id),
    CONSTRAINT uq_sepay_payment_code UNIQUE (payment_code),
    CONSTRAINT fk_sepay_payment_order FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE RESTRICT,
    CONSTRAINT chk_sepay_payment_amount CHECK (amount > 0)
) ENGINE=InnoDB DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE TABLE sepay_webhook_transactions (
    transaction_id BIGINT NOT NULL,
    payment_code VARCHAR(24) CHARACTER SET ascii COLLATE ascii_bin NULL,
    order_id BINARY(16) NULL,
    account_number VARCHAR(40) NULL,
    amount DECIMAL(12,2) NOT NULL,
    outcome VARCHAR(30) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    reason VARCHAR(60) NULL,
    received_at DATETIME(6) NOT NULL,
    CONSTRAINT pk_sepay_webhook_transactions PRIMARY KEY (transaction_id),
    CONSTRAINT fk_sepay_webhook_order FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE RESTRICT,
    INDEX idx_sepay_webhook_outcome_received (outcome, received_at)
) ENGINE=InnoDB DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
