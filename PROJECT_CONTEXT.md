# LyraShop backend — project handoff

Updated: 2026-12-10. Working tree based on commit `77483aa`.

## Current objective and decisions

- User authorized implementing the four initial review fixes, then working
  through cart metadata, direct product links and search pagination in order.
- User explicitly selected **7 days** for returns, keeping the backend policy.
- User removed clean-code-context and asked to proceed without it.
- Keep the single-ADMIN internal-testing scope. Do not treat saved context as
  permission to send emails, transfer money, or deploy to external services.

## Implemented

- AddressService serializes mutations on the user row and changes managed
  addresses, replacing the stale JPQL bulk-clear approach. Unchanged saves and
  repeated default selection preserve the default; changing/deleting it leaves
  one default. The storefront locks the current-default checkbox and explains
  how to choose another address.
- CheckoutGuard acquires a dedicated `checkout_guards` row before any consistent
  checkout read. Native upsert uses the surrounding JPA transaction. No user/cart
  FK is used on this mutex table, avoiding lock inversion with cart edits.
- Same idempotency key replays the original order. A new checkout with an active
  unpaid, unexpired SePay order returns 409 / `PENDING_SEPAY_ORDER`. The shop
  resumes that QR after a conflict. Paid/cancelled/expired orders do not block.
- New orders persist `shippingRecipientName` independently of profile/address
  changes. Older clients may omit it and use the buyer's name at creation time.
  Existing order recipients remain null rather than being guessed.
- V54 adds `orders.shipping_recipient_name` and `checkout_guards`. Snapshots,
  schema inventory (42 application tables), dev baseline and README are V54.
  On existing Flyway-managed databases, restart the updated backend normally;
  do not baseline or reimport snapshots just to apply this migration.

## Changed paths

- `src/main/java/com/lyrashop/address/{service,repository}/`
- `src/main/java/com/lyrashop/order/{service,dto,entity,repository}/`
- `src/main/java/com/lyrashop/exception/GlobalExceptionHandler.java`
- `src/main/resources/db/migration/V54__persist_shipping_recipient_name.sql`
- `src/main/resources/application-dev.yml`, `README.md`, database snapshots/docs.
- Main MySQL integration tests and AddressService unit tests.
- Follow-up: cart DTO/service and service tests, ProductController,
  ProductService/ProductSpecifications, SecurityConfig and catalog/cart API tests.
  Storefront changes are tracked in its separate PROJECT_CONTEXT.md.

## Observed checks

- Final `gradlew.bat --no-daemon check bootJar`: passed, **353 tests**, no
  failures/errors/skips; Docker/MySQL/Nginx integration tests were included.
- Regressions cover four concurrent default creates, repeated/default unchanged
  saves, four concurrent same/different-key QR requests, cancellation/retry,
  409 API conflicts, recipient persistence/profile independence, API validation
  and customer/admin JSON responses.
- The old ignored review probes under `target/review-20261209` assert obsolete
  buggy behavior and use the former DTO signature. Do not run them as regressions;
  the desired-behavior cases are now in normal tests.
- No local customer database or external service was modified during this work.
- Final storefront `npm test`: **62 passed**; `npm run build` passed.
- Cart regression verifies primary image/name/slug/product ID and live stock
  through the API; unit/frontend regressions cover zero stock and quantity 99.
- Slug API regression builds a 102-product catalog, confirms the target is not
  on page one but appears on page two, resolves full detail anonymously by slug,
  retains UUID lookup and rejects missing/invalid/inactive product/category.

## Completed catalog/cart follow-up

- User authorized working through the remaining fixes in order. Cart metadata
  no longer depends on the first catalog page: CartItemResponse now adds product
  ID/name/slug, primary image URL and current variant stock. Images are loaded
  in one query for cart products. CartContext consumes cart lines directly and
  removed its module-lifetime catalog cache; quantity increases respect stock/99.
  Images preserve primary-first, then repository sort-order/ID precedence.
- GET /api/v1/products/by-slug/{slug} is public and returns the same complete
  detail as UUID lookup with active-product/category checks. Invalid slugs use
  404. The storefront uses it for direct/reloaded links; detail caching shares
  in-flight requests only. No database migration was needed for this batch.
- Search uses 12-item API pages and totalElements; keyword/category/sort/page
  persist in URLs. Filter changes reset page zero and out-of-range pages clamp
  to the last page. Request errors have retry UI distinct from empty results.
- Restart the updated backend and reload the storefront together. Existing
  Flyway databases still apply pending V54 normally, without reimport/baseline.

## Browser regression batch

- Browser journeys now use storefront Playwright 1.65.2, Edge on
  Windows, desktop and mobile profiles, one worker. scripts/browser-test-backend.mjs
  builds bootJar, creates a disposable pinned MySQL container and starts a fresh
  Java process on 18080/18081. Frontend/admin use 13000/15174 with explicit proxy
  and VITE_API_URL overrides; browser requests are restricted to test ports.
  .env is not read by the backend fixture. SMTP/order emails, bank polling and
  automatic payment confirmation are disabled. V10 seeds the test admin, so
  bootstrap credentials cannot introduce a different admin while one exists.
- Full browser suite: **10 passed** (five journeys at desktop/mobile viewport
  sizes), no skipped tests, real MySQL/API/shop/admin. Covers search pagination,
  Back/reload, direct item 105, simulated outage/retry, address cascading,
  unpaid QR preservation/cancel, two-tab additions, automatic payment-status
  polling after manual admin confirmation, selected-item COD/admin delivery,
  and public 3-star/blank-comment reviews after a delivered purchase.
  Windows cleanup now resolves the real java.home executable and terminates only
  its spawned process tree. Cleanup was verified: no test containers or listeners
  remained. Browser artifacts/logs are ignored by Git; see the storefront README.
- Browser visual inspection found fabricated product-detail review counts,
  average/sales badges and praise fallback. The storefront now shows real zero
  review state, removes the unsupported sold badge/praise, and passes `rating`
  (not `score`) to Stars. Frontend **62 tests/build passed** and admin **58 tests/
  build passed**. Search and related-product grids now keep four desktop columns
  and two mobile columns. After visual inspection, both focused desktop/mobile
  layout checks passed; the final frontend production build was rechecked.

## Remaining separate work

- 2026-12-10 dependency remediation is complete in the separate UI repositories:
  storefront audit **9 -> 0**, admin **10 -> 0** (all severities). Frontend
  **62 tests/build passed**, admin **60 tests/build passed** (two new form
  validation regressions), and **10 browser journeys passed** with the upgraded
  graph. Exact versions/changed UI paths are recorded in their own handoffs.
- This repository only changed browser-test-backend.mjs for Docker readiness
  preflight and suppressing stale prior-run logs before the new JVM starts.
  Docker Desktop was initially stopped; it was started to complete the disposable
  E2E run. No Java business code, schema, customer DB or released migration was
  changed for dependency remediation. Last full Java suite remains 353 tests;
  bootJar and the real-API browser suite were verified in this batch.
- Extend browser coverage to returns, vouchers and further error paths; mobile
  here is Chromium/Edge viewport emulation, not an actual Safari/iOS run.
- Real carrier, refund-transfer, SMTP/bank and production readiness checks are
  separate integration/operational work. These checks used disposable services
  and mocked mail; no deployment or real bank/refund/carrier action occurred.
