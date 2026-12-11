# LyraShop Backend

Spring Boot REST API for the LyraShop e-commerce platform.

Chatbot Gemini/OpenAI: cấu hình khóa và gói miễn phí trong [AI_SUPPORT_CHAT.md](docs/AI_SUPPORT_CHAT.md).

## Requirements

- Java 21
- Docker with a running Linux container engine

Gradle is provided through the repository wrapper.

## Verify

On Windows:

```powershell
.\gradlew.bat --no-daemon clean check
```

On Linux or macOS:

```sh
./gradlew --no-daemon clean check
```

The verification suite starts a disposable MySQL 8.0 container when Docker is
reachable. Locally, `check` skips those Testcontainers tests if Docker Desktop
is down. CI always runs them (`CI=true`). Force a skip with `-PskipDockerTests`.

CI also runs `bash .github/scripts/test-compose-deployment.sh` to build the
runtime image and verify the private network boundary end to end.

## Adding an endpoint

Public product list accepts clothing size as `variantSize`, `clothingSize`, or
a non-numeric `size` (for example `size=M`). Numeric `size` is still page size;
use `pageSize` when both are needed.

Keep new business routes under an existing prefix so Security and Nginx stay untouched:

1. Put ADMIN handlers under `/api/v1/admin/**` with `@PreAuthorize("hasRole('ADMIN')")`.
2. Put customer cart/order handlers under `/api/v1/cart/**` or `/api/v1/orders/**`.
   Profile stays on `/api/v1/me`.
3. Add a MockMvc test for anonymous `401`, wrong role `403`, and the happy path.
4. Only add a Security matcher or Nginx `location` when the path is a **new prefix** (not under `admin`, `cart`, `orders`, `me`, `payments`, or `files`).
5. Keep auth, health, and public catalog matchers explicit. Unknown prefixes stay deny-all.

Ambiguous paths (trailing slash, matrix parameters) are still rejected by the Nginx map.

## Run locally

Gradle, Maven, CI, and both Docker stages use Java 21.

The recommended development setup runs MySQL in Docker and the API on the
host. Flyway owns this database: do not import any SQL snapshot into it.

1. Start Docker Desktop and wait until it is ready.
2. Check `.env` before starting. `bootRun` automatically loads `.env`, and its
   values override the defaults in the `dev` profile. If `.env` contains
   `DB_URL=...:3306`, the API will connect to that host database instead of the
   local Docker database. For the local Docker workflow, either remove the
   three database entries from `.env` or set them to:

```dotenv
DB_URL=jdbc:mysql://127.0.0.1:3307/lyrashop_db?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true
DB_USERNAME=lyrashop
DB_PASSWORD=lyrashop_local
```

3. From the repository root, run:

```powershell
.\scripts\local-up.ps1
```

On Linux or macOS:

```sh
chmod +x scripts/local-up.sh scripts/local-down.sh
./scripts/local-up.sh
```

The script starts MySQL on `127.0.0.1:3307` (container port `3306`), then runs
the API with the `dev` profile. On an empty database, Flyway creates
`flyway_schema_history`, applies V1-V54, and loads the sample catalog.

- API: `http://127.0.0.1:8080`
- Readiness: `http://127.0.0.1:8081/actuator/health/readiness`
- Liveness: `http://127.0.0.1:8081/actuator/health/liveness`

The `dev` profile disables the mail health indicator because the local stack
does not include an SMTP server. Set `MANAGEMENT_HEALTH_MAIL_ENABLED=true` when
an SMTP server is available at the configured host and port. Use the readiness
endpoint to determine whether the API and database are available.

Stop MySQL with `.\scripts\local-down.ps1` (or `./scripts/local-down.sh`).

Verify the running API:

```powershell
curl.exe http://127.0.0.1:8081/actuator/health/readiness
curl.exe http://127.0.0.1:8080/api/v1/products
```

Register a customer (password at least 12 characters). PowerShell mangles inline JSON, so use a file:

```powershell
@'
{"email":"you@example.com","password":"LocalPass1234","fullName":"Local User"}
'@ | Set-Content -Encoding ascii register.json
curl.exe -sS -X POST http://127.0.0.1:8080/api/v1/auth/register `
  -H "Content-Type: application/json" `
  --data-binary "@register.json"
```

Login returns `accessToken`. Send it as `Authorization: Bearer ...` on cart, orders, and admin routes. Refresh cookies are `Secure`; use the access token for local HTTP calls.

Local admin (after the first `dev` boot): `admin@lyrashop.local` /
`AdminPass1234`.

Flyway's sample users are also available on a database initialized from V1:

- `user@lyrashop.local` / `Password1234!`
- `hoangmai@gmail.com` / `Password1234!`
- `leminh@gmail.com` / `Password1234!`

The `dev` profile is for this machine only. Production still uses `compose.yaml` with secret files and no published database port.

### Current internal-testing scope

- Store operations use the single `ADMIN` account. The current workflow does
  not require separate employee accounts or employee permissions.
- Customer accounts can browse products, manage cart and wishlist, place COD
  orders, track orders, review completed purchases, and submit return requests.
- SePay QR is shown when bank code, account number, and account name are configured.
  COD remains available.
- Refund actions in the admin UI record a refund that has already been sent
  through the real payment channel; they do not transfer money.
- The storefront terms and privacy pages are marked as internal-testing
  documents and must receive legal review before public launch.

Before public launch, configure and verify TLS/DNS, production SMTP, SePay and
automated refund reconciliation, a shipping carrier, e-invoices/tax handling,
database backups and restore drills, monitoring/alerts, and final legal/privacy
content. Do not expose the Vite development servers or the default local admin
credentials to the Internet.

On first `dev` boot with no ADMIN row, the API creates `admin@lyrashop.local` /
`AdminPass1234` (override with `BOOTSTRAP_ADMIN_EMAIL` and
`BOOTSTRAP_ADMIN_PASSWORD`). Production leaves those empty unless you set the
same variables. An existing admin can also `PUT /api/v1/admin/users/{id}/role`
with `{"role":"ADMIN"}` or `{"role":"CUSTOMER"}`. The last remaining admin
cannot be demoted.

### Workbench inspection database

The SQL exports are for inspection or review in a separate MySQL database.
They are not the normal way to initialize the backend database.

- `lyrashop_schema.sql` and `database/01_schema.sql` contain the V1-V54
  structure. They are destructive: each run drops and recreates
  `lyrashop_db`.
- `database/02_seed_data.sql` loads the sample users, catalog, orders,
  vouchers, and required brand settings.
- `database/lyrashop_db.sql` combines the schema and seed data into one import.

For a complete Workbench import, either run `database/lyrashop_db.sql` once,
or run these files in order:

1. `database/01_schema.sql`
2. `database/02_seed_data.sql`

Do not run only the schema file and then expect products or sample accounts to
exist. Do not rerun the schema file after adding data or creating Flyway
history, because it drops the database.

If the backend must intentionally use a database imported through Workbench,
run both files first, then establish Flyway history once:

```powershell
.\gradlew.bat bootRun --args="--spring.profiles.active=dev --spring.flyway.baseline-on-migrate=true --spring.flyway.baseline-version=54"
```

After the baseline succeeds, use the normal command:

```powershell
.\gradlew.bat bootRun
```

Never baseline a schema-only import before loading `02_seed_data.sql`.
Baselining tells Flyway to skip V1-V54, including their seed operations; the
result is an empty catalog and missing sample accounts.

Check an imported database with:

```sql
SELECT COUNT(*) AS products FROM products;             -- expected: 76
SELECT COUNT(*) AS variants FROM product_variants;     -- expected: 361
SELECT COUNT(*) AS users FROM users;                    -- expected: 4
SELECT COUNT(*) AS brand_settings FROM brand_settings; -- expected: 1
SELECT version, description, success
FROM flyway_schema_history
ORDER BY installed_rank;
```

Do not import any snapshot into the Docker MySQL used by `local-up`; the API
applies `src/main/resources/db/migration` there automatically.

### Database troubleshooting

- `Found non-empty schema ... but no schema history table`: either recreate an
  empty database and let Flyway migrate it, or baseline only after a complete
  V54 Workbench schema-and-seed import.
- `Duplicate column name`: an old or partial schema is being reused. Do not
  continue individual `ALTER TABLE` statements; use the current destructive
  snapshot for an inspection database, or reset the Flyway-managed local
  database.
- Products return an empty page: verify that migrations V10, V12, and V51 ran, or
  load `database/02_seed_data.sql` into an intentionally baselined Workbench
  database.
- `Brand settings are not configured`: V28 repairs the required singleton on
  Flyway-managed databases. A database snapshot baselined at V54 must have the
  seed file loaded before baseline.

## Authentication API

- `POST /api/v1/auth/register` creates an active `CUSTOMER` account.
- `POST /api/v1/auth/login` returns a short-lived HS256 access token and starts
  a seven-day refresh-token family for an active account.
- `GET /api/v1/auth/csrf` bootstraps the CSRF header after a browser reload.
- `POST /api/v1/auth/refresh` rotates the refresh token and returns a new
  access token.
- `POST /api/v1/auth/logout` requires the bearer access token, revokes the
  current refresh-token family, and clears the authentication cookies.
- `GET /api/v1/me` returns the signed-in account. `PUT /api/v1/me` updates
  `fullName` and `phone`. Email cannot be changed.

COD orders stay unpaid until delivered. `SEPAY` QR checkout requires only
`SEPAY_BANK_CODE`, `SEPAY_ACCOUNT_NUMBER`, and `SEPAY_ACCOUNT_NAME`. After the
customer places an order, the storefront shows a QR with the exact order amount
and a unique payment code. With no webhook, the order stays unpaid until an
admin checks the incoming bank transfer and clicks "Xác nhận đã nhận tiền SePay"
in the admin order detail. Unpaid SePay orders reserve stock for 30 minutes by
default, including orders awaiting a manual bank check. Set
`ORDER_SEPAY_PAYMENT_TTL` to change this window. The QR response exposes
`expiresAt` for the countdown. The expiration job runs once a minute, cancels
overdue unpaid orders, and restores stock, voucher usage, and spent loyalty
coins once. A QR display alone does not prove payment.

Once a payment is confirmed, its deadline is removed; fulfillment delays do not
automatically cancel a paid order. After the deadline, manual confirmation is
rejected even before the expiration job runs. Late webhooks are retained for
reconciliation and never revive an expired/cancelled order. API polling also
checks unpaid SePay orders cancelled in the last 24 hours for late transfers;
after that window, review bank records or use webhook delivery for reconciliation.
V47 gives existing pending unpaid SePay orders without a deadline a one-time
30-minute grace period from migration time and removes stale deadlines on paid
SePay orders. It does not cancel or restore stock inside the migration.
For local development, add the three bank values to `.env` and start the API
with `scripts/local-up.ps1` (or `scripts/local-up.sh`); these scripts load the
SePay settings. No HTTPS URL or webhook secret is needed for this manual flow.

Optional automatic confirmation requires `SEPAY_WEBHOOK_SECRET`. Use a SePay
Test Mode bank account and webhook secret for testing. Configure SePay's
payment-code extraction with prefix
`LYRA` and a 16-character alphanumeric suffix. Set its webhook URL to
`https://<api-host>/api/v1/payments/sepay/webhook` and enable HMAC-SHA256
signatures. The order response contains `sepay.qrUrl`, the bank details,
amount, unique payment code, and deadline. The storefront displays these at
`/payment/sepay/{orderId}` and polls the order status. With a configured webhook,
only a signed incoming
webhook matching code, bank account, amount, and payable order marks it paid.
Duplicate transaction IDs are ignored. Mismatches and late payments appear in
`GET /api/v1/admin/payments/sepay/reconciliation` for manual review. No SePay
API token is needed for this QR and webhook integration.
If SePay leaves the webhook `code` empty or truncates it, the backend can extract the exact
`LYRA` payment code from `content`; SePay payment-code recognition should still
be enabled when webhook filters depend on the code.

For an automatic local demo with no manual transaction entry, set
`SEPAY_DEMO_AUTO_CONFIRM=true` in the backend `.env` and restart `bootRun` with
the `dev` profile. Keep `SEPAY_WEBHOOK_SECRET` configured and do not use
`SEPAY_API_MODE=sandbox` and the demo account `0000000001`. New SePay orders created after that restart receive a
signed fake incoming transfer after about 15 seconds; the QR page shows `PAID`
on its next 10-second status check. This is only a UI/backend demonstration:
the order is confirmed even if nobody scans the QR, and no bank or SePay Test
Mode transaction is created. The feature is absent outside the `dev` profile
and disabled by default. Turn it off before testing real webhook delivery.

For a quick local checkout test without opening the SePay dashboard, create a
new SePay order and copy its payment code and exact amount from the QR page.
With the backend running and `SEPAY_WEBHOOK_SECRET` set in its `.env`, run:

```powershell
.\scripts\simulate-sepay-payment.ps1
```

PowerShell prompts for `PaymentCode` and `Amount`; enter the **new order's**
values (amount in VND without separators). The script
reads the configured receiving account and webhook secret from `.env`, signs a
test webhook, and sends it only to `http://127.0.0.1:8080` by default. The QR
page should show confirmation on its next status poll (within about 10 seconds).
This exercises the local webhook and UI flow; it does not create a SePay Test
Mode transaction or test SePay's delivery, filters, or public tunnel. Use the
SePay Test Mode simulator for that end-to-end check. Do not run this against
real customer orders.

As a fallback when webhook delivery is missed, the backend can poll SePay API
v2 for pending payment codes. Add `SEPAY_API_TOKEN` and set `SEPAY_API_MODE` to
`sandbox` for a Test Mode token or `live` for a production token. The token is
only used server-side. The poller checks incoming transaction code or memo,
receiving account, exact amount, transaction time, and pending order state
before marking an order paid. It processes up to ten pending orders per 30
seconds and retries on later runs if the API is unavailable. API v2 sandbox
and live tokens are separate. No public webhook URL is needed for polling.
The storefront still refreshes order status every ten seconds.

### Admin SePay reconciliation

In `LyraShop-admin`, open **Đối soát SePay** at `/payments/sepay`. The page
shows open cases and immutable resolution history. It previews the selected
order before payment matching, requires a bank reference for an external refund,
and asks for confirmation before saving. This page is restricted to ADMIN.

All reconciliation routes require an ADMIN bearer token:

- `GET /api/v1/admin/payments/sepay/reconciliation` lists up to 200 unresolved cases.
  Transaction IDs are strings so numeric webhook IDs retain all digits in browsers.
- `POST /api/v1/admin/payments/sepay/reconciliation/{source}/{transactionId}/resolve`
  closes one case. `source` is `WEBHOOK` (positive numeric transaction ID) or
  `API` (UUID transaction ID).
- `GET /api/v1/admin/payments/sepay/reconciliation/resolved` lists the latest
  200 resolutions, including the admin, timestamp, linked order, note, and reference.

Resolution requests contain `action`, a required `note` (up to 1000 characters),
and an optional `reference` (up to 100 characters):

- `CONFIRM_PAYMENT`: applies a verified incoming transfer to an unpaid, pending
  SePay order. Supply `orderId` when the payment code was not recognized. A
  transaction already linked to an order cannot be moved to another one. The
  amount and receiving account must exactly match the saved payment request;
  expired/cancelled/paid orders, outgoing transfers, and invalid transaction
  times cannot be overridden.
- `REFUND_RECORDED`: records that an unapplied transfer has already been refunded
  outside the system. A bank `reference` is required. This action does not send
  money or create an order refund; use the order refund route for money already
  applied to an order.
- `DISMISS`: closes a duplicate, unrelated, or otherwise reviewed case with a note.

For `REFUND_RECORDED` and `DISMISS`, omit `orderId`; the original order link is
retained. Original transaction amounts and mismatch reasons remain available
in the transaction tables. Resolutions are immutable. Retrying the same action,
order, note, and reference returns the original result; changing a closed case
returns `409`. Concurrent processing is serialized with payment callbacks.

Example for a transfer with an unrecognized code:

```json
{
  "action": "CONFIRM_PAYMENT",
  "orderId": "<order UUID>",
  "note": "Verified the incoming transfer against the bank statement"
}
```

For a local Test Mode run without a public domain, start the backend with
`scripts/local-up.ps1`, then run
`cloudflared tunnel --url http://127.0.0.1:8080`. Copy the **actual**
`https://*.trycloudflare.com`
hostname printed by cloudflared and append
`/api/v1/payments/sepay/webhook` in the SePay dashboard. A placeholder URL is
not a valid webhook URL. Check `https://<actual-host>/api/v1/payments/sepay/status`
first; it should return JSON. Keep both processes running during the test.
On Docker Desktop, the cloudflared client can run without installing it on
Windows: `docker run --rm cloudflare/cloudflared:latest tunnel --url http://host.docker.internal:8080`.
This temporarily exposes the dev backend;
use test data and replace the default local admin credentials first.
The Docker Compose edge restricts the HTTP Host header to `API_SERVER_NAME`,
so use the direct local backend for a quick tunnel unless the tunnel is
configured to send that origin Host header.

Product images still accept an https URL. Admins can also `POST` multipart
field `file` to `/api/v1/admin/products/{id}/images` (JPEG, PNG, or WebP, up
to 2 MiB). Nginx allows that image path a 2 MiB body; other admin JSON stays
at 8 KB. The stored path is `/api/v1/files/{uuid}.{jpg|png|webp}` and
`GET /api/v1/files/{filename}` serves it without authentication. Compose
keeps files in the `uploads_data` volume at `/app/uploads`.

Login responses contain only `accessToken`, `tokenType`, and `expiresIn`
and are marked `no-store`. Passwords are treated as opaque input and are never
trimmed or returned. Raw refresh tokens are never returned in JSON or stored in
the database. They are carried only in the host-only
`__Secure-LyraShopRefresh` cookie with `HttpOnly`, `Secure`, `SameSite=Strict`,
and `Path=/api/v1/auth`.

Browser clients must use credentialed requests. Keep the `X-XSRF-TOKEN` value
from the login response header in memory and send it on refresh and logout.
After a page reload, call `GET /api/v1/auth/csrf` with credentials enabled to
obtain the header again before refreshing. The CSRF cookie is also host-only,
`HttpOnly`, `Secure`, and `SameSite=Strict`; frontend code does not read it.

## Failed deliveries and shipment returns

In the admin order detail, **Xử lý giao hàng** supports four explicit actions.
All routes below are `POST /api/v1/admin/orders/{id}/delivery/{action}` with
an ADMIN bearer token and JSON `{"reason":"..."}` (required, 1–400 characters):

| Action | Required state | Result |
| --- | --- | --- |
| `fail` | `SHIPPING` | `DELIVERY_FAILED`; records the failure reason, time, and failure count |
| `retry` | `DELIVERY_FAILED` | `SHIPPING`; records a new delivery attempt |
| `return-to-shop` | `DELIVERY_FAILED` | `RETURNING_TO_SHOP`; records the return reason and start time |
| `receive-return` | `RETURNING_TO_SHOP` | `RETURNED_TO_SHOP`; records physical warehouse receipt |

Reporting failure, retrying, or starting a return does not release stock or
change payment status. Confirm warehouse receipt only after receiving and
checking the whole shipment. Receipt restores its inventory, releases voucher
usage, and returns spent loyalty coins once. Duplicate or out-of-order actions
return `409`; concurrent receipts cannot restore stock twice. Generic status
updates cannot bypass these actions, and customers cannot confirm receipt while
an order is failed or returning to the shop.

An unsuccessful COD shipment stays unpaid and earns no delivery loyalty coins.
If delivery succeeds after a retry, the normal COD collection and loyalty flow
applies. A paid SePay shipment remains paid after warehouse return until an
external refund is recorded through the existing order refund endpoint. Partial
refunds are supported up to the remaining order total. This does not transfer
money. Customer return requests after successful delivery remain a separate flow.

Warehouse-returned orders are excluded from revenue, best sellers, and membership
spend. Dashboard counts and admin notifications include delivery problems and
paid warehouse returns awaiting a refund. The storefront shows delivery failure,
return progress, and the outstanding refund rather than asking for payment again.
V48 adds the delivery fields and allowed states without changing existing orders.

## Browser regression suite

With Docker (Linux containers), Java/Gradle and both UI dependency sets installed,
run `npm --prefix ../LyraShop-frontend run test:e2e`. Playwright starts the shop
and admin on dedicated loopback ports, builds this backend and uses
`scripts/browser-test-backend.mjs` to create a disposable pinned MySQL database.
It never reads this repository's `.env` or uses an existing customer database.
Mail, bank polling and automatic payment confirmation are disabled. The suite
uses the real local API and admin UI; bank transfers/carrier calls are not made.

The five journeys run at desktop and mobile viewport sizes: catalog/search and
direct links, network-error recovery, unpaid QR Back/reload/cancel, two-tab QR
confirmation preserving later cart additions, and selected-item COD through
admin fulfillment and real review display. See the storefront README for
browser prerequisites, ports, artifacts and commands. The fixture terminates its
own Java process and removes its disposable MySQL container after the run.

## Cart metadata and product lookup

Every cart response (including selected-item quotes and cart mutations) includes
`productId`, `productName`, `productSlug`, `imageUrl` and current variant `stock`
on each line, in addition to pricing and quantity. `imageUrl` uses the primary
product image, falling back to its first sorted image, or null when absent.
The storefront no longer loads or caches the first 100 catalog products to
display the cart. Stock is refreshed from the cart response and quantity controls
respect stock and the server limit of 99 units.

`GET /api/v1/products/by-slug/{slug}` returns the same full public product detail
as the UUID route, including variants and images. Inactive products and inactive
categories remain hidden. Direct storefront links and reloads use this endpoint
instead of scanning the first catalog page. Product detail reads only share
in-flight requests; completed reads are not cached for the browser session.

Search uses server pagination (12 products per page), reports `totalElements`,
and keeps keyword, category, sort and page in the URL. Filter changes return to
page one; an out-of-range page redirects to the last available page. Request
failures display a retry action instead of an empty-search message.

## QR checkout and cart retention

Creating an unpaid SePay order reserves stock but keeps its products in the
customer cart. Going back from the QR screen, reloading, cancelling an unpaid
order, or letting it expire does not remove those cart items. The storefront
offers to resume the existing QR order or cancel it before placing another.

Once a valid payment is confirmed (manually, by webhook/API, or by reconciliation),
the same database transaction subtracts only that order's purchased quantities
from its original cart rows. Extra quantities and other products added later
remain. A deleted and subsequently re-added cart row is a new selection and is
preserved. Replayed payment notifications do not consume the cart again.
COD still clears the cart when the order is placed.

V53 stores the nullable original cart row ID on each new order item. Existing
orders remain unlinked because their checkouts already cleared the cart; their
payment confirmation must not remove newer cart items. No historical cart
contents are recreated by this migration.

## Checkout recipient and concurrent requests

New checkouts serialize on a dedicated per-customer guard row before reading idempotency
or pending-order state. Replaying the same `Idempotency-Key` returns the original
order. A different request while a non-expired unpaid SePay order is pending
returns `409` with code `PENDING_SEPAY_ORDER`; this also prevents accidentally
placing COD alongside that pending QR checkout. The storefront offers to resume
the existing QR order. Cancel or finish that payment before placing a new order.
Different customers do not share the checkout lock. The guard is independent of
cart/user foreign keys to avoid reversing the lock order used by cart edits.

`POST /api/v1/orders` accepts `shippingRecipientName` (trimmed, at most 255
characters), and order responses return that persisted snapshot to the customer
and admin. The storefront always supplies the entered recipient. Older clients
that omit it use the buyer's current name at creation time. Later profile/address
changes do not change the recipient on an existing order. V54 adds the nullable
column; historical orders stay null and are labelled as missing a saved recipient.

Saved addresses retain exactly one default while addresses remain. Saving an
unchanged default or selecting it repeatedly is safe. Select another address to
change the default; deleting the default chooses a remaining address. Address
mutations serialize per user and update managed entities rather than clearing
defaults with a bulk update that can leave stale entity state.

The agreed return-request window is **7 days after delivery**. Storefront return
copy uses that window; `GET /api/v1/store-policy` and each order's `returnDeadline`
remain the authoritative API values. These are requests for return/refund, not
an automatic size-exchange or bank-transfer service.

## Dashboard revenue reports

`GET /api/v1/admin/dashboard` accepts optional paired `from` and `to` dates,
for example `?from=2026-11-01&to=2026-11-30`. Both dates are inclusive calendar
days in `Asia/Ho_Chi_Minh`; choose 1–366 days. Missing, reversed, or invalid
ranges return `400`. Omitting both dates keeps the all-time report.
The existing ADMIN, ORDER_MANAGER, and SUPPORT permissions apply.

`summary` contains net `paidTotal`, `grossPaidTotal`, `refundedTotal`,
`paidOrderCount`, `averagePaidOrder`, `completionRate`, and `totalOrders`.
Filtered reports also include `period`, an equally long `previous` summary,
and a daily `series` with zero rows for days without payments. Each series row
has `date`, `paidTotal`, `grossPaidTotal`, and `refundedTotal`.
The existing `revenue`, `orders`, and `bestSellers` fields remain available.

Money and best sellers use `paid_at`, falling back to `created_at` for legacy
paid orders without a payment timestamp. Order status counts and delivery
completion use `created_at`. A later refund restates the original payment
period; this report does not group cash movements by refund date.

Gross totals include PAID and REFUNDED orders. Net totals subtract recorded
refunds, capped at the order total; cancelled and warehouse-returned shipments
are excluded entirely. Net totals include shipping and gift wrapping. Fully
refunded eligible orders still count as previously paid, with zero net revenue.
Averages and completion rates are null when their denominator is zero.

Best sellers rank the top ten products by net units, then net merchandise
revenue. Units decrease only when a customer return reaches RECEIVED,
PARTIALLY_REFUNDED, or REFUNDED; requesting or approving a return has no effect.
Merchandise revenue excludes shipping/gift fees and allocates voucher and coin
discounts proportionally across the item snapshots. Recorded refunds are
allocated to returned items by their original item value, with any excess
redistributed across retained merchandise. Cent rounding preserves the order's
merchandise total. Products with no net units are omitted. Receiving a return
does not subtract money until a refund is recorded.

The admin dashboard defaults to the latest 30 Vietnamese calendar days, with
7/30/90-day shortcuts and a custom range. Its chart, metrics, best sellers, and
order pipeline use the same report request. The three latest orders are
explicitly labelled as all-time and fetched separately with pagination.
V50 adds payment/date and creation/date indexes without changing order data.

## Transactional order emails

Order emails are enabled by default and use the existing SMTP outbox. Configure:

```dotenv
ORDER_EMAIL_ENABLED=true
ORDER_EMAIL_FRONTEND_URL=https://shop.example.com
ORDER_EMAIL_FROM=orders@example.com
```

`ORDER_EMAIL_FRONTEND_URL` is the storefront base URL, without a query string,
fragment, or credentials. Each email links to `/orders/{id}`; the customer still
needs to sign in to the account that placed the order. Configure `MAIL_HOST`,
`MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_SMTP_AUTH`, and `MAIL_STARTTLS`
for the SMTP service. The sender must be accepted by that service. Local defaults
point to SMTP on port 1025 and storefront port 3000. Compose forwards these values.
`MAIL_CONNECTION_TIMEOUT`, `MAIL_READ_TIMEOUT`, and `MAIL_WRITE_TIMEOUT` are in
milliseconds and default to 5000.

Customers receive Vietnamese emails for order placement, seller confirmation,
preparation, shipment, delivery, cancellation/expiration, SePay payment receipt,
updated waybills, failed/retried delivery, shipment return, customer return
requests and decisions, warehouse receipt, and recorded refunds. Refund messages
include the recorded amount/reference and cumulative refund total; returning a
paid shipment does not claim that its payment has already been refunded. COD
placement does not ask for online payment. Shipping address and phone fields,
payment credentials, and authentication tokens are not copied into these emails.

The order change, tracking event, and queued email commit together. A rolled-back
change creates no notification. Each tracking event has one immutable outbox
entry; idempotent checkout/payment retries and identical waybill updates do not
create another email. A cancelled and resubmitted return request is a new event
and produces a new email. Free-form tracking scans entered by an admin do not
generate lifecycle emails.

The worker sends up to 50 due emails every 30 seconds by default. SMTP failures
retry after 2, 4, 6, and 8 minutes, then remain `FAILED` after the fifth failed
attempt. Concurrent workers lock the same email and respect its retry time.
SMTP is not called from checkout or payment transactions, so SMTP downtime does
not undo a committed order. The queue is deduplicated per event; SMTP delivery
can still repeat if a server accepts an email but its acknowledgement is lost
before the sent state commits.

Inspect delivery metadata without reading message bodies:

```sql
SELECT id, event_key, recipient, subject, status, attempts, next_attempt_at, sent_at
FROM email_outbox
WHERE event_key LIKE 'order:%'
ORDER BY id DESC
LIMIT 100;
```

Set `ORDER_EMAIL_ENABLED=false` to stop creating new order emails. Existing queued
emails, authentication emails, and newsletter confirmations are unaffected.
V49 adds the unique nullable `event_key` column. Existing emails are preserved;
historical order events are not backfilled or sent again.

## Run with Docker Compose

The Compose stack runs MySQL, the backend, and Nginx. Only Nginx publishes a
host port; the backend and database stay on isolated Docker networks.

Create local configuration and secret files:

```powershell
Copy-Item .env.example .env
New-Item -ItemType Directory -Force deploy/secrets | Out-Null
[guid]::NewGuid().ToString("N") |
    Set-Content -NoNewline deploy/secrets/mysql_password.txt
[guid]::NewGuid().ToString("N") |
    Set-Content -NoNewline deploy/secrets/mysql_root_password.txt
$jwtKey = New-Object byte[] 32
[System.Security.Cryptography.RandomNumberGenerator]::Fill($jwtKey)
[Convert]::ToBase64String($jwtKey) |
    Set-Content -NoNewline deploy/secrets/jwt_secret_base64.txt
```

Validate and start the stack:

```powershell
docker compose config --quiet
docker compose up --build --wait
curl.exe -H "Host: api.lyrashop.local" http://127.0.0.1:8080/nginx-health
```

The default edge binding is `127.0.0.1:8080`. The backend runs as UID/GID
`10001` with a read-only root filesystem, and its Actuator readiness endpoint
is bound only to `127.0.0.1:8081` inside the backend container. MySQL data is
stored in the `mysql_data` named volume. Uploaded product images are stored in
the `uploads_data` named volume. Keep both MySQL secret files stable
for the lifetime of that volume. Changing a file does not rotate credentials in
an initialized database; use `ALTER USER` or deliberately reset the local
volume. Remove the volume only when a full local database reset is intended:

```powershell
docker compose down
docker compose down --volumes
```

JWT access tokens use HS256 with a Base64-encoded key of at least 32 random
bytes. Compose mounts that key from `JWT_SECRET_BASE64_SECRET_FILE`; it is not
stored in the backend container environment. The default access-token lifetime
is 15 minutes and may only be configured between 15 and 30 minutes.
Refresh-token families have a fixed seven-day lifetime by default, configured
with `REFRESH_TOKEN_TTL`. Rotation does not extend that absolute expiry.

### Email in Docker Compose

Compose forwards the `MAIL_*`, `EMAIL_VERIFICATION_*`, `PASSWORD_RESET_*`,
and `NEWSLETTER_*` values from `.env` to the backend. To enable verification,
set `EMAIL_VERIFICATION_REQUIRED=true` and configure an SMTP host and port
reachable from inside the backend container. `localhost` refers to that
container, not the Docker host. Set `MAIL_USERNAME`, `MAIL_PASSWORD`,
`MAIL_SMTP_AUTH`, and `MAIL_STARTTLS` to match the SMTP provider.

Set `EMAIL_VERIFICATION_FRONTEND_URL` and `PASSWORD_RESET_FRONTEND_URL` to the
storefront authentication page, and `NEWSLETTER_FRONTEND_URL` to its landing
page. Replace the `.local` sender addresses with addresses authorized by the
SMTP provider. The defaults in `.env.example` are for local development; they
will generate unusable links in a public deployment.

After changing these values, recreate the backend container and register a new
customer to verify delivery and the email-confirmation flow. Password reset and
newsletter messages use the same SMTP configuration. Keep SMTP credentials out
of committed files; Compose passes `MAIL_PASSWORD` as a container environment
variable, so use a deployment secret mechanism before exposing this stack
publicly.

This Compose file closes direct host-port access to the backend and database,
but it is not the complete public production deployment. Keep the loopback
binding until TLS, firewall rules, DNS, backup, and monitoring are configured.

Authentication resource guards are configurable through:

- `AUTH_MAX_REQUEST_BODY_BYTES` (default `8192`)
- `AUTH_MAX_CONCURRENT_PASSWORD_HASHES` (default `2`)
- `AUTH_RETRY_AFTER_SECONDS` (default `1`)

The password-operation limit is local to each application instance and covers
both registration hashing and login verification. Production ingress must also
enforce shared authentication rate limits and request-size caps.

## Nginx authentication ingress

The production ingress template is
`deploy/nginx/templates/default.conf.template`. The official Nginx
container renders it through `envsubst`; set
`NGINX_ENVSUBST_FILTER=^(API_|AUTH_|BACKEND_|LOGIN_|LOGOUT_|REFRESH_|REGISTRATION_)`
so Nginx
runtime variables remain intact. Required deployment values are documented in
`.env.example`. `REGISTRATION_CORS_ALLOWED_ORIGIN` must also be present in
the backend `CORS_ALLOWED_ORIGINS` list. The shared
`AUTH_MAX_REQUEST_BODY_BYTES` value keeps the edge and application body caps
aligned for registration; `LOGIN_MAX_REQUEST_BODY_BYTES` may apply a stricter
edge cap to the smaller login payload.

The ingress applies independent per-IP and global quotas to registration,
login, refresh, and logout; caps all authentication request bodies; overwrites
client-supplied forwarding headers; and returns stable problem responses for
`429` and `413`. Refresh and logout bodies are capped at 1024 bytes. Edge error
responses preserve credentialed CORS semantics without logging authentication
cookies or CSRF headers.
Independent zones prevent a flood against one authentication flow from
exhausting the other. Rate-limit state is shared by all workers and backend
replicas behind one Nginx instance, but resets when that instance restarts and
is not shared across multiple Nginx instances.
The Docker DNS resolver refreshes recreated backend container addresses
without requiring an Nginx restart.

This control is active only when the backend port is private and all public API
traffic passes through Nginx. Do not publish backend port `8080` directly.
When another load balancer or CDN is added, configure Nginx real-IP handling
with explicit trusted CIDRs; never trust inbound forwarding headers globally.

Flyway migrations belong in `src/main/resources/db/migration`. Hibernate validates the migrated schema and never creates or updates it.
