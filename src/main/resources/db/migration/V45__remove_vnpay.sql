-- Intentionally remove legacy VNPay orders and their gateway records.
-- MySQL DDL commits implicitly, so finish the dependent-row cleanup first.
START TRANSACTION;

-- A pending order still reserves stock. Cancelled orders were already restored.
UPDATE product_variants pv
JOIN (
    SELECT oi.variant_id, SUM(oi.quantity) AS quantity
    FROM order_items oi
    JOIN orders o ON o.id = oi.order_id
    WHERE o.payment_method = 'VNPAY' AND o.status = 'PENDING'
    GROUP BY oi.variant_id
) reserved ON reserved.variant_id = pv.id
SET pv.stock = pv.stock + reserved.quantity,
    pv.version = pv.version + 1,
    pv.updated_at = CURRENT_TIMESTAMP(6);

-- Reverse the net loyalty effect of every removed order, including returns.
CREATE TEMPORARY TABLE removed_vnpay_loyalty AS
SELECT la.user_id, la.coin_balance AS balance_before, la.coin_debt AS debt_before,
       COALESCE(SUM(lt.amount), 0) AS net_amount
FROM loyalty_accounts la
JOIN orders o ON o.user_id = la.user_id AND o.payment_method = 'VNPAY'
LEFT JOIN loyalty_transactions lt ON lt.order_id = o.id
GROUP BY la.user_id, la.coin_balance, la.coin_debt;

UPDATE loyalty_accounts la
JOIN removed_vnpay_loyalty adjustment ON adjustment.user_id = la.user_id
SET la.coin_balance = CASE
        WHEN adjustment.net_amount > 0
            THEN GREATEST(0, adjustment.balance_before - adjustment.net_amount)
        ELSE adjustment.balance_before
             + GREATEST(0, -adjustment.net_amount - adjustment.debt_before)
    END,
    la.coin_debt = CASE
        WHEN adjustment.net_amount > 0
            THEN adjustment.debt_before
                 + GREATEST(0, adjustment.net_amount - adjustment.balance_before)
        ELSE GREATEST(0, adjustment.debt_before + adjustment.net_amount)
    END;

DELETE cri FROM customer_return_items cri
JOIN customer_return_requests crr ON crr.id = cri.return_request_id
JOIN orders o ON o.id = crr.order_id
WHERE o.payment_method = 'VNPAY';

DELETE r FROM order_refunds r
JOIN orders o ON o.id = r.order_id
WHERE o.payment_method = 'VNPAY';

DELETE ia FROM inventory_adjustments ia
JOIN orders o ON o.id = ia.order_id
WHERE o.payment_method = 'VNPAY';

DELETE sat FROM sepay_api_transactions sat
JOIN orders o ON o.id = sat.order_id
WHERE o.payment_method = 'VNPAY';

DELETE swt FROM sepay_webhook_transactions swt
JOIN orders o ON o.id = swt.order_id
WHERE o.payment_method = 'VNPAY';

DELETE spr FROM sepay_payment_requests spr
JOIN orders o ON o.id = spr.order_id
WHERE o.payment_method = 'VNPAY';

DELETE vpa FROM vnpay_payment_attempts vpa
JOIN orders o ON o.id = vpa.order_id
WHERE o.payment_method = 'VNPAY';

DELETE FROM orders WHERE payment_method = 'VNPAY';

DELETE FROM payment_methods WHERE UPPER(provider) = 'VNPAY';
DELETE FROM admin_audit_logs WHERE path LIKE '%/payments/vnpay%';

COMMIT;
DROP TEMPORARY TABLE removed_vnpay_loyalty;

DROP TABLE vnpay_payment_attempts;

ALTER TABLE orders DROP CHECK chk_orders_payment_method;
ALTER TABLE orders ADD CONSTRAINT chk_orders_payment_method
    CHECK (payment_method IN ('COD', 'SEPAY'));
