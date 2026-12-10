# LyraShop database snapshot

This directory is the review/import snapshot derived from the backend's
Flyway migrations V1-V54. Flyway migrations remain the source of truth for the
running application.

## Files

- `01_schema.sql`: drops and recreates `lyrashop_db`, then applies the tables,
  indexes, foreign keys, checks, and all structural changes. It contains no
  seed records.
- `02_seed_data.sql`: seed/demo records only, plus the data normalization that
  is required when those older records are loaded directly into the final
  schema.
- `lyrashop_db.sql`: the two files above combined for a one-file import into an
  empty MySQL 8.0+ inspection database.

Run `01_schema.sql` before `02_seed_data.sql`. Running `01_schema.sql` again
deletes the imported data and any Flyway history. These files are for a
disposable inspection database; do not run them against the local Docker
database managed by Flyway.

Do not baseline a schema-only import. Load `02_seed_data.sql` first, then use
baseline version 54 only when the backend intentionally points at this
Workbench database. Otherwise the V1-V54 data migrations are skipped and the
catalog remains empty.

Regenerate all snapshots after adding a migration:

```powershell
.\scripts\generate-db-snapshot.ps1
```

## Current inventory

The final schema contains 42 application tables:

Flyway V45 removes the VNPay gateway table and deletes all VNPay orders,
dependent transaction records, saved VNPay payment tokens, and related admin
audit entries. It restores stock reserved by pending orders and reverses the
removed orders' net loyalty effect. Back up the database before applying V45;
these deletions cannot be recovered from the migration.

V47 gives existing pending unpaid SePay orders without a deadline a 30-minute
grace period from migration time, and clears stale deadlines from paid SePay
orders. The migration does not cancel orders or adjust stock; the normal
expiration job releases unpaid reservations after their deadline.

V48 adds failed-delivery and shipment-return states plus their reasons, times,
and failure counter on `orders`. Existing rows receive a zero failure count;
the migration does not move stock or change payment status.

V49 adds a unique nullable event key to `email_outbox` for transactional order
notifications. It preserves existing rows and does not enqueue historical events.

V50 adds order payment/date and creation/date indexes for dashboard reports.
It does not change existing financial or order data.

V53 adds the nullable original cart row ID to `order_items`. New QR checkouts
retain their cart until payment is confirmed. Legacy orders remain unlinked,
so their later confirmation cannot delete newer cart selections.

V54 adds nullable `orders.shipping_recipient_name` for the recipient captured at
checkout. It leaves historical orders unchanged because the buyer's current
profile is not reliable evidence of the original recipient. Its `checkout_guards`
table supplies a transaction-scoped lock per customer without locking cart/user
parent rows. Guard rows contain no payment state and require no timeout reset.

| Area | Tables |
| --- | --- |
| Identity and security | `users`, `refresh_sessions`, `password_reset_tokens`, `email_verification_tokens` |
| Catalog | `categories`, `products`, `product_variants`, `product_images`, `reviews` |
| Cart and wishlist | `carts`, `cart_items`, `wishlist_items`, `wishlist_shares` |
| Orders and fulfillment | `orders`, `order_items`, `tracking_events`, `customer_return_requests`, `customer_return_items`, `customer_return_evidence`, `return_evidence_uploads`, `order_refunds`, `sepay_payment_requests`, `sepay_webhook_transactions`, `sepay_api_transactions`, `sepay_reconciliation_resolutions` |
| Promotions | `promotions`, `promotion_products`, `vouchers`, `voucher_redemptions` |
| Customer profile | `shipping_addresses`, `payment_methods`, `search_history`, `newsletter_subscriptions`, `loyalty_accounts`, `loyalty_transactions`, `customer_support_notes` |
| Operations and content | `email_outbox`, `brand_settings`, `inventory_adjustments`, `admin_audit_logs`, `admin_notification_reads`, `checkout_guards` |

V52 adds 12 active vouchers (five fixed discounts, four capped percentage
discounts, and three shipping offers), bringing the sample catalog to 15 codes.
Existing voucher codes and redemption history are preserved. The added offers
are valid from 2026-01-01 through 2030-12-31, with order minimums and usage limits.
Restart the backend to apply V52 to an existing Flyway-managed database; do not
reimport the destructive schema snapshot.

The supplied seed data creates 596 records:

| Table | Records |
| --- | ---: |
| `users` | 4 |
| `categories` | 4 |
| `products` | 76 |
| `product_variants` | 361 |
| `product_images` | 76 |
| `reviews` | 29 |
| `orders` | 3 |
| `order_items` | 4 |
| `carts` | 1 |
| `cart_items` | 1 |
| `promotions` | 1 |
| `promotion_products` | 20 |
| `vouchers` | 15 |
| `brand_settings` | 1 |

Tables not listed in the record summary intentionally start empty and are
filled by normal application activity.

## Compatibility fixes in the split data file

- Seeded `order_items` now include the mandatory `product_id` introduced by
  V14.
- Seeded orders receive the correct `subtotal_amount`, matching the V13
  backfill.
- Pending seeded orders receive `expires_at`, matching the V22 backfill.
- All V9-V50 tables, columns, constraints, indexes, and required settings
  missing from the old V1-V8 snapshot are included.
