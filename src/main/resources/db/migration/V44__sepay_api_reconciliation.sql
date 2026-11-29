ALTER TABLE sepay_payment_requests
    ADD COLUMN last_api_poll_at DATETIME(6) NULL,
    ADD INDEX idx_sepay_requests_api_poll (last_api_poll_at, created_at);

CREATE TABLE sepay_api_transactions (
    transaction_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    payment_code VARCHAR(24) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    order_id BINARY(16) NOT NULL,
    account_number VARCHAR(40) NOT NULL,
    amount DECIMAL(12,2) NOT NULL,
    outcome VARCHAR(30) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    reason VARCHAR(60) NULL,
    received_at DATETIME(6) NOT NULL,
    CONSTRAINT pk_sepay_api_transactions PRIMARY KEY (transaction_id),
    CONSTRAINT fk_sepay_api_order FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE RESTRICT,
    INDEX idx_sepay_api_outcome_received (outcome, received_at)
) ENGINE=InnoDB DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
