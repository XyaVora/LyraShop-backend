-- Preserve the recipient entered at checkout. Historical recipients cannot be
-- inferred reliably from the buyer's current profile, so legacy orders stay NULL.
ALTER TABLE orders ADD COLUMN shipping_recipient_name VARCHAR(255) NULL;

-- Deliberately independent of user/cart foreign keys: acquire this mutex before
-- reading checkout state without inverting cart-edit or inventory lock order.
-- Its row persists; the exclusive lock is released on transaction commit/rollback.
CREATE TABLE checkout_guards (
    user_id BINARY(16) NOT NULL,
    CONSTRAINT pk_checkout_guards PRIMARY KEY (user_id)
) ENGINE=InnoDB;
