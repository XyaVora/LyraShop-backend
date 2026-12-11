# LyraShop backend — project handoff

Updated: 2026-12-12. Working tree based on commit `5df38a7`.

## Current objective and decisions

- Current request: fix the pasted Illegal mix of collations error in chatbot
  product search. Unicode name queries now avoid the ASCII slug predicate;
  existing type/variant-price constraints remain. Checks use disposable MySQL,
  without real AI requests or customer database changes.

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

## OpenAI customer support integration — 2026-12-10

- Added support package: validated DTOs, configuration, Responses HTTP client,
  read-only product/order knowledge, bounded tool loop, per-process guard and
  public status/chat controller. Model defaults to gpt-5.4-mini, server-only key.
- Existing ProductService active/category checks and OrderService owner lookup
  are reused. Search checks stock, size/color and actual price on the same variant
  (24 candidates, 3 cards). Model cannot choose a user ID; order lookup uses JWT
  subject and returns sanitized summaries, never recipient/address/phone/notes.
- Policy/contact come from StorePricing, RETURN_WINDOW and BrandService. Current
  product UUID or slug is looked up through active catalog services. Tool output,
  including encrypted reasoning, is replayed with store:false; no conversation DB.
- Bounded request: 500-char message, 8 history entries of 800 chars, 32 KiB body;
  at most 3 provider calls/4 tool executions, 2,000 output tokens/call. Timeout
  3s connect/12s read. Guard: 3 concurrent turns, 10/minute per identity or socket
  peer, 60/minute global. Limits are per JVM; shared proxy guests share IP quota.
- SecurityConfig permits only GET status and POST chat; business body filter and
  Nginx enforce 32 KiB for chat. Proxy read timeout 60s. Compose forwards server
  config. API errors hide provider bodies/keys and rate limits use Retry-After.
- .env.example/README/docs/AI_SUPPORT_CHAT.md document setup. No real key was
  created, added to .env or sent to any provider; default remains disabled. User
  needs AI_CHAT_ENABLED=true, OPENAI_API_KEY and a backend restart to enable it.
- Browser fixture explicitly strips OPENAI_/AI_CHAT_ and disables provider calls.
  No dependency, schema, migration, real customer DB or bank/SMTP action changed.
- Observed: full backend suite 369 passed, 0 skipped/failures. Additional real
  Nginx test passed for accepted/chunked/oversize chat bodies. Final focused
  support/body-limit tests passed after tool-output ordering/readability review.
  Frontend 73 tests/build passed; 8 focused desktop/mobile browser cases passed,
  including history, trusted cards/navigation, outages/fallback and session clear.
  Provider HTTP is mocked. Live credentials, model access and Vietnamese response
  quality remain unverified until a real key is available.
- Next: activate and perform a small live smoke/evaluation after the user has a
  key. Distributed quotas, broader catalog retrieval and staff inbox are separate
  future work. Storefront details are in its own PROJECT_CONTEXT.md.

## Gemini integration and Free-tier setup — 2026-12-10

- Added GeminiChatClient (native generateContent, key header, JSON tool schema,
  original content/thought-signature replay, grouped parallel tool results,
  bounded output, finish-reason checks, redacted errors and explicit quota 429).
  SupportChatClient selects exactly the configured provider; no paid fallback.
- AI_CHAT_PROVIDER defaults to gemini, GEMINI_CHAT_MODEL to gemini-3.1-flash-lite
  (official pricing currently lists Free-tier input/output). Separate GEMINI_API_KEY
  and optional existing OpenAI settings. Canonical record constructor is explicitly
  bound after full integration checks caught overload-based Spring binding failure.
- Gemini exposes only public product tools, policy/contact. Order questions are
  answered locally; even unexpected recent_orders tool calls get no order data.
  Local questions/history containing obvious emails/phone/UUID/order terms are
  excluded from Gemini requests. This is not exhaustive PII detection; users must
  not type personal data into free Gemini. No provider request contains server-side
  private order results. Current OpenAI mode keeps its existing owner-only tools.
- Status now includes provider (no keys/model). Frontend displays Gemini privacy
  guidance, routes order lookup locally and filters private history. Existing
  identity reset/pending-response guard, product cards and fallback stay in place.
- .env.example, application.yml, compose.yaml, docs/AI_SUPPORT_CHAT.md, README
  updated. Browser fixture strips GEMINI_ too, and explicitly disables its key.
  No dependency/schema/migration, real DB, bank/SMTP, deployment or key creation.
- Observed: full backend 378 tests passed with 0 failures/skips; frontend 75 tests
  and production build passed; 10 focused desktop/mobile browser cases passed,
  including Gemini local orders/history exclusion/quota fallback. Gemini HTTP is
  mocked for header/schema/native tool loop and blocked/truncated/error responses.
  Screenshots inspected. Live keys, Free-tier eligibility/quota and answer quality
  remain unverified. See docs for creation/activation and quota troubleshooting.
- Next: user creates an eligible Free-tier AI Studio key, sets AI_CHAT_ENABLED=true,
  AI_CHAT_PROVIDER=gemini, GEMINI_API_KEY, restarts backend and tests two short turns.
  A billing-enabled Google project may charge; code cannot force Google Free tier.

## Recommendation type/price regression — 2026-12-12

- Root paths allowed description matches (shirts mentioning pants), trusted model
  keyword/budget changes, and fallback ignored budget. Fixed all three paths.
- SupportProductCriteria extracts explicit product family and Vietnamese money
  bounds from customer turns only. Supports nghìn/ngàn/k, triệu/tr, formatted
  amounts and ranges; above/below are strict, from/at-most are inclusive. A follow-up
  price retains the prior family; a new family resets its inherited price bound.
  A correct specific model query (e.g. quần tây) is retained, unrelated keywords
  are replaced, conflicting category removed and explicit bounds take priority.
- Search/detail cards are checked against customer type and matching stocked
  variants. No matching result yields a deterministic clarification, never an
  unrequested switch to shirts or a relaxed budget. This is a bounded Vietnamese
  constraint parser, not a full natural-language intent engine.
- ProductService.listForSupport searches title/slug, not description; SQL checks
  active stocked variant size/color/actual price together before paging 24 matches.
  Existing public catalog search keeps its previous broader description/base-price
  behavior. Product cards include only matching variants, so displayed minimum
  price cannot come from a cheaper nonmatching variant.
- Storefront fallback mirrors family/budget/history checks and filters matching
  variants before showing cards. It examines up to 100 API candidates and does
  not silently offer another product family when no match is found.
- Paths: support/SupportProductCriteria.java, SupportChatService/Knowledge,
  catalog/product/service/ProductService and ProductSpecifications, targeted unit
  tests and LyraShopApplicationTests. Frontend helper/tests/e2e are recorded there.
- Observed: full backend 384 passed, 0 skipped/failures, including transactional
  MySQL regression with 25 cheap pants, an expensive matching variant with low
  base price, and a shirt mentioning pants. Final criteria/service checks passed
  after retaining valid specific keywords. Frontend 79 tests/build passed; all
  12 focused desktop/mobile browser cases passed, including exact reported query.
- No new dependency/schema/migration, real AI API call, deployment, bank/SMTP or
  customer DB mutation. Docker Desktop was started for disposable checks. Restart
  updated backend/reload storefront before retrying; live provider prose was not
  evaluated, but incorrect model tool arguments and product cards are guarded.

## Unicode support-search collation fix — 2026-12-12

- User log traced the error to ProductSpecifications.nameOrSlugKeyword via
  ProductService.listForSupport/SupportChatKnowledge.search. The new title-only
  query omitted the existing generic-search ASCII guard: Unicode LIKE parameters
  cannot be coerced to products.slug's CHARACTER SET ascii / COLLATE ascii_bin.
- nameOrSlugKeyword now searches only the UTF-8 product name for non-ASCII
  keywords, and retains name-or-slug search for ASCII keywords. Literal escaping,
  title-only matching, active-stock/variant-price filters and paging remain.
  No schema/collation migration, data conversion, dependency or frontend change.
- Added two parameterized real-MySQL regressions for "quần tây" and "áo sơ mi",
  explicitly asserting the slug column is ascii_bin. Both reproduced the user's
  SQLException before the code fix. Added ASCII slug-only coverage where the name
  does not contain the query. Fixtures are transactional and rolled back.
- Observed after fix: full backend 387 tests passed, zero failures/errors/skips;
  bootJar built successfully. Includes prior pants/budget and ownership/privacy
  regressions. No real provider call, production DB, key, bank or SMTP change.
- Next: restart the user's backend with the updated code/build and retry the
  accented product query. No database reimport/baseline or frontend rebuild needed.
