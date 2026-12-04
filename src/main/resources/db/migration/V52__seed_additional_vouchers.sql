-- Extend the voucher catalog without changing existing codes or redemptions.
-- Fixed validity matches the original demo vouchers; no first-order or category
-- restrictions are advertised because the voucher service does not enforce them.
INSERT INTO vouchers (id, code, label, voucher_type, discount_type, discount_value,
    max_discount_amount, minimum_order_amount, starts_at, ends_at, total_usage_limit, per_user_limit)
SELECT seed.id, seed.code, seed.label, seed.voucher_type, seed.discount_type, seed.discount_value,
    seed.max_discount_amount, seed.minimum_order_amount,
    '2026-01-01 00:00:00', '2030-12-31 23:59:59', seed.total_usage_limit, seed.per_user_limit
FROM (
    SELECT UNHEX('10000000000000000000000000000004') AS id, 'LYRA20K' AS code,
        'Giảm 20.000đ cho đơn từ 200.000đ' AS label, 'discount' AS voucher_type,
        'FIXED' AS discount_type, 20000 AS discount_value, NULL AS max_discount_amount,
        200000 AS minimum_order_amount, 1000 AS total_usage_limit, 5 AS per_user_limit
    UNION ALL SELECT UNHEX('10000000000000000000000000000005'), 'LYRA30K',
        'Giảm 30.000đ cho đơn từ 350.000đ', 'discount', 'FIXED', 30000, NULL, 350000, 1000, 5
    UNION ALL SELECT UNHEX('10000000000000000000000000000006'), 'LYRA80K',
        'Giảm 80.000đ cho đơn từ 1.000.000đ', 'discount', 'FIXED', 80000, NULL, 1000000, 800, 3
    UNION ALL SELECT UNHEX('10000000000000000000000000000007'), 'LYRA100K',
        'Giảm 100.000đ cho đơn từ 1.500.000đ', 'discount', 'FIXED', 100000, NULL, 1500000, 500, 3
    UNION ALL SELECT UNHEX('10000000000000000000000000000008'), 'LYRA200K',
        'Giảm 200.000đ cho đơn từ 2.500.000đ', 'discount', 'FIXED', 200000, NULL, 2500000, 300, 2
    UNION ALL SELECT UNHEX('10000000000000000000000000000009'), 'LYRA5',
        'Giảm 5%, tối đa 50.000đ, cho đơn từ 150.000đ', 'discount', 'PERCENT', 5, 50000, 150000, 2000, 10
    UNION ALL SELECT UNHEX('10000000000000000000000000000010'), 'LYRA12',
        'Giảm 12%, tối đa 120.000đ, cho đơn từ 600.000đ', 'discount', 'PERCENT', 12, 120000, 600000, 1000, 5
    UNION ALL SELECT UNHEX('10000000000000000000000000000011'), 'LYRA15',
        'Giảm 15%, tối đa 200.000đ, cho đơn từ 1.000.000đ', 'discount', 'PERCENT', 15, 200000, 1000000, 500, 3
    UNION ALL SELECT UNHEX('10000000000000000000000000000012'), 'LYRA20',
        'Giảm 20%, tối đa 300.000đ, cho đơn từ 1.800.000đ', 'discount', 'PERCENT', 20, 300000, 1800000, 300, 2
    UNION ALL SELECT UNHEX('10000000000000000000000000000013'), 'SHIP150',
        'Miễn phí vận chuyển cho đơn từ 150.000đ', 'shipping', 'FREESHIP', 0, NULL, 150000, 2000, 5
    UNION ALL SELECT UNHEX('10000000000000000000000000000014'), 'SHIP300',
        'Miễn phí vận chuyển cho đơn từ 300.000đ', 'shipping', 'FREESHIP', 0, NULL, 300000, 1500, 10
    UNION ALL SELECT UNHEX('10000000000000000000000000000015'), 'SHIP500',
        'Miễn phí vận chuyển cho đơn từ 500.000đ', 'shipping', 'FREESHIP', 0, NULL, 500000, 1000, 15
) AS seed
WHERE NOT EXISTS (SELECT 1 FROM vouchers existing WHERE existing.code = seed.code);
