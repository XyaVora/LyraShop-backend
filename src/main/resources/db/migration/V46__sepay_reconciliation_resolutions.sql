CREATE TABLE sepay_reconciliation_resolutions (
    source VARCHAR(10) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    transaction_id VARCHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    action VARCHAR(30) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    order_id BINARY(16) NULL,
    note VARCHAR(1000) NOT NULL,
    reference VARCHAR(100) NULL,
    resolved_by BINARY(16) NOT NULL,
    resolved_at DATETIME(6) NOT NULL,
    CONSTRAINT pk_sepay_reconciliation_resolutions PRIMARY KEY (source, transaction_id),
    CONSTRAINT fk_sepay_resolution_order FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE RESTRICT,
    CONSTRAINT fk_sepay_resolution_admin FOREIGN KEY (resolved_by) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT chk_sepay_resolution_source CHECK (source IN ('WEBHOOK', 'API')),
    CONSTRAINT chk_sepay_resolution_action CHECK (action IN ('CONFIRM_PAYMENT', 'REFUND_RECORDED', 'DISMISS')),
    CONSTRAINT chk_sepay_resolution_note CHECK (CHAR_LENGTH(TRIM(note)) > 0),
    CONSTRAINT chk_sepay_resolution_reference CHECK (
        action <> 'REFUND_RECORDED' OR (reference IS NOT NULL AND CHAR_LENGTH(TRIM(reference)) > 0)
    ),
    CONSTRAINT chk_sepay_resolution_payment_order CHECK (action <> 'CONFIRM_PAYMENT' OR order_id IS NOT NULL),
    INDEX idx_sepay_resolution_time (resolved_at, source, transaction_id)
) ENGINE=InnoDB DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
