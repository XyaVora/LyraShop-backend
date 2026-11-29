CREATE TABLE vnpay_payment_attempts (
    txn_ref VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    order_id BINARY(16) NOT NULL,
    amount DECIMAL(12,2) NOT NULL,
    status VARCHAR(30) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    created_at DATETIME(6) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    processed_at DATETIME(6) NULL,
    response_code VARCHAR(2) NULL,
    transaction_status VARCHAR(2) NULL,
    transaction_no VARCHAR(32) NULL,
    reconciliation_reason VARCHAR(50) NULL,
    CONSTRAINT pk_vnpay_payment_attempts PRIMARY KEY (txn_ref),
    CONSTRAINT fk_vnpay_payment_attempts_order FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE RESTRICT,
    CONSTRAINT chk_vnpay_payment_attempts_amount CHECK (amount > 0),
    CONSTRAINT chk_vnpay_payment_attempts_status CHECK (status IN (
        'PENDING', 'SUCCEEDED', 'FAILED', 'RECONCILIATION_REQUIRED'
    )),
    INDEX idx_vnpay_attempts_order_created (order_id, created_at, txn_ref),
    INDEX idx_vnpay_attempts_status_created (status, created_at)
) ENGINE=InnoDB DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
