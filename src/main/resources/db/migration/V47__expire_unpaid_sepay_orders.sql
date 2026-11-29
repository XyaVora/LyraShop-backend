-- Give existing unpaid QR orders a deployment grace period rather than
-- immediately expiring orders created under the old unlimited reservation policy.
UPDATE orders
SET expires_at = DATE_ADD(UTC_TIMESTAMP(6), INTERVAL 30 MINUTE)
WHERE payment_method = 'SEPAY' AND status = 'PENDING'
  AND payment_status = 'UNPAID' AND expires_at IS NULL;

-- A received payment must not be cancelled merely because fulfillment is delayed.
UPDATE orders
SET expires_at = NULL
WHERE payment_method = 'SEPAY' AND status = 'PENDING'
  AND payment_status = 'PAID' AND expires_at IS NOT NULL;
