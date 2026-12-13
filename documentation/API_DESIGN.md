# REST API contracts

**Phase06 complete and verified (2026-12-11):** customer requests, intake/receiving, atomic deposits, scoped batch inventory and movement history;217 passing tests and Phase04/05/06 packaged smokes PASS. Original174 tests and74 pure core files are preserved. Phase07 is not started and requires approval. Java21 runtime and visual UML remain unverified.

Status: **Phase04 account endpoints implemented in source, runtime acceptance pending**. Other system endpoints remain plans. Base `/api/v1`; JSON DTOs; session cookies and CSRF per [security](SECURITY_DESIGN.md). All private queries are scoped before pagination. IDs are opaque UUID strings. Lists use `page` (0-based), `size` (default20, max100), allowlisted `sort`, and return `{items,page,size,total}`.

## Transport contract

Money/rates/quantities are decimal strings: `"amountBdt":"2100.00"`, `"quantityKg":"400.000"`, `"priceBdtPerKg":"35.125000"`. No client-computed authoritative balances. Java DTO parsing uses `BigDecimal` and rejects excess precision/overflow; database encoding is described in [database design](DATABASE_DESIGN.md). UTC instants are ISO8601 to seconds, business dates `YYYY-MM-DD`; include `currency:"BDT"`, `businessTimeZone:"Asia/Dhaka"` in relevant responses.

Nonsecret mutations require `Idempotency-Key` (opaque bounded string). Store request hash, actor, operation, and result reference in the same transaction; identical replay returns original result without repeating effects; changed payload/key conflicts409. Sensitive inventory commands require `If-Match: "<batch-version>"`; missing precondition428, stale412. Idempotency replay is checked before stale-version rejection, with current actor authorization still enforced. Deletes below are state changes only unless explicitly draft-item removal.

Success200 reads/commands,201 resource creation with Location,204 logout;400 malformed input;401 unauthenticated;403 forbidden;404 private foreign resource/not found;409 business conflict/duplicate/capacity;422 valid syntax but invalid domain data;429 rate limit;503 temporary backend failure. Recommendation fallback can return201 with explicit `status` and `INSUFFICIENT_DATA` rather than pretending successful provider advice. Error DTO: `{code,message,fieldErrors,correlationId}`; no stack trace/hash/provider headers.

## Endpoints and DTO summary

O=owner; S=assigned staff (or assigned manager executing operational work); M=assigned manager; A=admin. These are capabilities plus resource checks, not role-only access.

| Method/path | Actor | Input -> result |
| --- | --- | --- |
| POST `/auth/register` | Public | email,password,displayName,FARMER/TRADER,phone,address -> pending account ID/status; never hash |
| GET `/auth/csrf` | Public/session | -> current CSRF token using reviewed Spring SPA integration |
| POST `/auth/login` | Public | credentials -> rotated session and safe user summary |
| POST `/auth/logout` | Session | CSRF -> invalidate session |
| GET/PATCH `/me` | Self | safe profile/contact fields -> updated profile; role not editable |
| POST `/users` | A | staff/manager account and activation details -> provisioned account; no public admin creation |
| POST `/users/{id}/status` | A | ACTIVE/SUSPENDED with reason -> status |
| GET/POST `/warehouses` | Auth read / A write | name,location,operatorId -> warehouse |
| POST `/warehouses/{id}/assignments` | A | userId -> assignment; only staff/manager |
| DELETE `/warehouses/{id}/assignments/{userId}` | A | -> revoke operational assignment |
| GET/POST `/products`, `/product-categories` | Auth read / A write | names,category,quality ranges,allowedStorageTypes -> definition |
| GET/POST `/storage-units` | Auth read / A write | type,capacityKg,warehouseId optional -> registered unit |
| POST `/storage-units/{id}/assignment` | A | warehouseId or null -> assigned unit; reject if occupied |
| GET/POST `/storage-units/{id}/rates` | Auth read / M write | base/energy/ventilation rates,DAILY/MONTHLY_30_DAY,effectiveFrom -> immutable new snapshot |
| POST `/storage-requests` | O | warehouseId,productId,quantityKg,harvestOn/ownProduce or supplierLotReference -> SUBMITTED |
| GET `/storage-requests`, `/{id}` | O/S/M scoped | filters -> owner/operational request details |
| POST `/storage-requests/{id}/inspections` | S | condition,temperatureC,notes -> intake inspection |
| POST `/storage-requests/{id}/decision` | M | approve boolean,reason -> APPROVED/REJECTED |
| POST `/storage-requests/{id}/cancel` | O | reason -> CANCELLED before deposit |
| POST `/deposits` | S | requestId,unitId,acceptedKg,initialCostBdt,expiresOn -> deposit+batch IDs and version |
| GET `/batches`, `/batches/{id}` | O/S/M scoped | -> product,owner-safe summary,remainingKg,quality,rate,billing cursor,version |
| GET `/batches/{id}/movements` | O/S/M scoped | -> immutable movement history |
| POST `/batches/{id}/quality-inspections` | S | condition,temperatureC,remainingShelfDays,notes -> inspection/risk alerts |
| POST `/withdrawals` | O | batchId,quantityKg -> SUBMITTED (not reserved) |
| GET `/withdrawals`, `/{id}` | O/S/M scoped | -> quantity,status and release link if executed |
| POST `/withdrawals/{id}/decision` | M | approve boolean,reason -> APPROVED/REJECTED |
| POST `/withdrawals/{id}/cancel` | O | -> CANCELLED if not executed; cancel pending sale intent too |
| POST `/withdrawals/{id}/sale-intent` | O | revenueBdt,transportBdt,otherCostsBdt,buyerReference -> PENDING immutable sale intent for approved withdrawal |
| POST `/sale-intents/{id}/cancel` | O | -> CANCELLED before execution; revised terms need new withdrawal/intent |
| POST `/withdrawals/{id}/execute` | S | If-Match; intentId optional -> release,batch version,charge/invoice IDs,sale ID if direct |
| POST `/sales` | O | releaseId,quantityKg,revenueBdt,transportBdt,otherCostsBdt,buyerReference,soldAt -> AFTER_WITHDRAWAL sale; no stock deduction |
| GET `/sales`, `/sales/{id}` | O/M scoped | -> sale and Java-computed cost/profit attribution |
| GET `/batches/{id}/charge-estimate` | O/M scoped | asOf optional bounded -> labeled estimate (no persistence/invoice) |
| POST `/billing-runs` | M | warehouseId,cutoff -> new contiguous charges and owner invoices, exactly-once per segment |
| GET `/invoices`, `/{id}` | O/M scoped | -> items,total,paid,outstanding and derived payment state |
| POST `/invoices/{id}/issue` | M | -> ISSUED; no later item edits |
| POST `/invoices/{id}/void` | M | reason -> VOID only if unpaid; audit retains history |
| POST `/invoices/{id}/items` | M | draft only,description,handlingAmountBdt,batchId optional -> item; no arbitrary storage item amount |
| POST `/invoices/{id}/payments` | M | amountBdt,receiptReference -> recorded warehouse receipt (not online charge) |
| POST `/market-imports` | M/A | bounded CSV file,sourceId,provenance -> accepted count/rejections; atomic import on validation success |
| GET `/market-prices` | Auth | product,market,date range,provenance -> labeled observations/source/freshness |
| POST `/forecasts` | M/A | productId,market,asOfDate,horizonDays,provenance -> forecast or explicit insufficient-data result |
| GET `/forecasts/{id}` | Auth | -> PREDICTED label,method,input links,error metric,dates |
| POST `/batches/{id}/recommendations` | O/M scoped | forecastId optional -> validated advice or explicit fallback; no transaction execution |
| GET `/batches/{id}/recommendations` | O/M scoped | -> explanations,status,snapshot version,stale indicator |
| GET `/notifications` | Self | unread filter -> own notifications |
| POST `/notifications/{id}/read` | Self | -> read timestamp |
| GET `/dashboard`, `/reports/inventory`, `/reports/financial` | Scoped by role | from/to dates -> safe scoped aggregates/as-of labels |

`GET/POST /products` notation represents separate methods with distinct permissions. Operational GET `/storage-units` exposes safe capacity/type availability, not other owners' goods. Rate/payment/invoice queries never expose another owner's documents.

## Direct-sale sequence and inventory responses

Owner submits withdrawal -> manager approves -> owner submits sale intent with immutable terms -> assigned staff confirms physical fulfillment through execute. Java verifies intent owner/withdrawal, same batch version and still-approved state, bills old quantity, creates release/movement, decrements once, copies intent terms into sale, marks intent EXECUTED, and commits all with audit/idempotency. A pending intent blocks ordinary execution without that intent or explicit cancellation; this prevents forgetting an owner-confirmed sale. After-withdrawal POST `/sales` simply consumes unsold quantity from an existing release.

Example response (illustrative): `{releaseId:"…",batchId:"…",remainingKg:"600.000",version: 2,invoiceIds:["…"],saleId:null}`. Persisted audit captures acting staff and the owner-submitted intent. No endpoint exists for direct balance edits, arbitrary owner changes, executing an AI recommendation, or deleting history. Domain exceptions map to safe stable codes such as `INSUFFICIENT_STOCK`, `CAPACITY_EXCEEDED`, `INCOMPATIBLE_STORAGE`, `SALE_QUANTITY_EXCEEDED`, `STALE_VERSION`, and `IDEMPOTENCY_CONFLICT`.

## Phase04 transport refinements

See the [current endpoint table](PHASE04_COMPLETION_REPORT.md#5-implemented-api-endpoints). Profile/status commands require Idempotency-Key of8-128 letters/digits/underscore/hyphen; missing/invalid428, conflicting replay409. Replays return the current safe resource without repeating effects. Login/logout/registration/admin creation/password change are exempt: passwords never enter durable request fingerprints. Email uniqueness protects duplicate creation. Unknown JSON properties/trailing tokens are rejected. UserResponse exposes only id/email/displayName/role/status/phone/address; never a hash or revision. Phase04 domain validation returns400, not the future422 convention. Status reason is required but audit summaries remain generic and do not retain free-text reasons. All database-backed transport behavior awaits runtime tests.

## Phase05 implemented contract

The [endpoint table](PHASE05_COMPLETION_REPORT.md#9-implemented-rest-endpoints) is the current implemented catalog/facility contract. POST creates, PUT supplies a full allowed representation, POST status changes active state; no physical delete endpoints. All management reads require active authentication; all writes require CSRF and Idempotency-Key.

Category body: name,description,active. Product body: name,categoryId,description,measurementUnit=KG,shelfLifeDays,minimumCelsius,maximumCelsius,requiresAirflow,allowedStorageTypes,active. Warehouse body: operatorId,name,location,description,active; operatorId is immutable. Unit body: code,storageType,capacityKg,warehouseId nullable,minimumCelsius,maximumCelsius,hasAirflow,active; type immutable, moves use assignment endpoint. Rate body: effectiveFrom,period,baseRate,energyRate,ventilationRate; new immutable snapshots only. Decimal inputs accept JSON decimal strings/numbers through BigDecimal; responses use decimal strings.

Lists return items/page/size/total. q,active,page,size,sort are bounded; products filter categoryId/storageType, units warehouseId/storageType. Non-admin inactive visibility is scoped before pagination. Rate history returns the complete ordered snapshot list. Compatibility reports compatible/explanation/operational/availableCapacityKg/allocationPerformed=false/capacityAssessedForQuantity=false. Warehouse capacity distinguishes physical unused from active allocatable capacity. Error shape/status remains centralized. The former all-mutators rule now includes bounded PUT bodies and exact CORS PUT/DELETE permissions, with CSRF preserved.

## Phase06 implemented API

The [endpoint table](PHASE06_COMPLETION_REPORT.md#12-rest-api-endpoints) lists exact requests, inspections/decision/cancel/history/allocations, deposits, batches, scoped warehouse/unit inventory, movements and summaries. All mutations require CSRF and Idempotency-Key; unknown owner/operator/status/balance/timestamp fields are rejected. Decimals return as strings.

Request fields: productId,warehouseId,quantityKg,harvestOn/ownProduce or supplierLotReference; optional preferredStorageType,estimatedInitialCostBdt,intendedStorageDays,notes. Inspection fields: receivedKg,condition,accepted,temperatureCelsius,notes. Decision: approve,reason. Deposit: requestId,unitId,acceptedKg,initialCostBdt,expiresOn. Server chooses actor/IDs/timestamps/status.

Request/approval do not create stock or reserve space. Allocation returns items/suggestedUnitId/reason/reservationCreated=false, with per-unit eligibility explanations. Lists scope the actor before applying ownerId/warehouseId/productId/unitId/status/q/from/to/page/size; from/to are whole-second instants. Inventory summary group is total/product/warehouse/unit/customer, with paginated groups. Empty totals currently return an empty group list.

Batch responses retain original/remaining quantity, actual initial cost, receipt condition and immutable rate components/period, with billingActiveFrom=billedUntil=depositedAt on intake. Active customer required at approval/deposit; an inactive owner is409 for the otherwise authenticated operator. Unauthorized capabilities403, hidden foreign IDs404; input400, state/capacity/domain409, missing key428. No quantity mutation, release, invoice or payment route exists.

## Phase07 implemented endpoints — full manual verification pending

All writes require CSRF and Idempotency-Key. Assigned active managers manage finance; customers read their own invoices/estimates, managers read assigned scope, staff have no financial-document access. Admin financial-summary access is aggregate only. Issued records/items/payments are immutable; paymentState is derived UNPAID/PARTIALLY_PAID/PAID independently of ISSUED status.

- GET /batches/{id}/charge-estimate?asOf=instant; GET /billing-preview?warehouseId=uuid&cutoff=instant: read-only accrued unbilled/pinned-rate previews.
- POST /billing-runs {warehouseId,cutoff}: atomic owner-grouped issued invoices for contiguous quantity/time segments. No future cutoff, overlaps or automatic schedule.
- POST /invoices {ownerId,warehouseId}: empty draft; POST /invoices/{id}/items {description,handlingAmountBdt}: explicit approved owner-level fees; POST /invoices/{id}/issue.
- GET /invoices?warehouseId=&page=0&size=20; GET /invoices/{id}, /preview, /items, /payments, /history: scoped document/item/receipt history.
- POST /invoices/{id}/payments {amountBdt,receiptReference}: manual partial/full receipts, globally unique reference, atomic balance checks and outstanding-notification resolution.
- GET /financial-summary?warehouseId=: issued, storage, handling, collected, outstanding amounts; scoped customers/managers also receive accrued unbilled expenses. Product value/sales are excluded.
- POST /batches/{id}/quality-inspections {condition,temperatureCelsius,remainingShelfDays,observedDamagedKg,reviewOn,notes}; GET same path for immutable history; GET /batches/{id}/risk; POST /batches/{id}/monitoring-check evaluates and persists deduplicated in-app alerts.
- GET /notifications?unread=false&page=0&size=20; GET /notifications/unread-count; POST /notifications/{id}/read: own-only.

Manual monitoring checks/inspection writes emit inspection-required, deterioration, expiry/review and high-risk notifications; no unapproved scheduler or external provider. Configure stockpilot.quality.warning-days (default0: date reached) and stockpilot.quality.max-age-hours (default0: no assumed cadence). Risk is explainable configured rules, not validated prediction. Latest quality and review date are the first row in ordered inspection history; expiry remains the batch's configured expiresOn. Observed damage does not mean disposal or stock loss. Physical adjustments, batch-linked handling attribution, invoice void/refunds and external payments remain deferred. Money responses are decimal strings; lists/histories use explicit scoped fields.

## Phase08 implemented API — full regression pending

Base /api/v1. Session, fresh active account, CSRF, exact CORS and Idempotency-Key remain required. Customer identity, calculated allocations, timestamps of physical operations and status derive from the server. Unknown DTO fields are rejected. Money/quantity responses are strings; sale dates must be whole-second UTC instants, no later than now. GET histories accept warehouseId, batchId, page (default0), size (default20, max100); withdrawals also accept status. Scope applies before filters. Metadata in these new projections uses the documented database-style names (batch_id, owner_id, etc.).

| Method and path | Body / behavior |
| --- | --- |
| POST /withdrawals | {batchId,quantityKg}; own positive partial/full request, no reservation or stock deduction |
| GET /withdrawals; GET /withdrawals/{id} | Scoped list; detail includes immutable decision history |
| POST /withdrawals/{id}/approve | Assigned manager approval; no stock deduction |
| POST /withdrawals/{id}/reject | {reason}; assigned manager rejection |
| POST /withdrawals/{id}/cancel | Owner cancellation before execution/rejection/cancellation; cancel pending intent first |
| GET /withdrawals/{id}/billing-preview | Owner/assigned manager: accrued unbilled batch storage, issued owner/warehouse invoice totals, payments and outstanding balance; releaseRequiresPayment=false |
| POST /withdrawals/{id}/release | {quantityKg}; assigned manager/staff physical release, exactly approved quantity |
| POST /withdrawals/{id}/sale-intents | Owner-confirmed {revenueBdt,transportBdt,otherCostBdt,buyerReference} for approved withdrawal |
| GET /sale-intents/{id}; POST /sale-intents/{id}/cancel | Owner/assigned-manager detail; owner cancellation while pending |
| POST /withdrawals/{id}/direct-sale | {quantityKg}; assigned operator atomically executes confirmed intent, physical release and sale |
| GET /releases; GET /releases/{id} | Operational history, eligibleUnsoldKg; only owner/assigned manager receives costs/sales |
| POST /sales | Own {releaseId,quantityKg,revenueBdt,transportBdt,otherCostBdt,buyerReference,soldAt}; AFTER_WITHDRAWAL sale never changes inventory |
| GET /sales; GET /sales/{id}; GET /sales-summary?warehouseId= | Owner/assigned manager financial history and realized revenue, allocated product/storage costs, transport, other costs and profit |

Both release writes additionally require If-Match: "<batchVersion>" (quoted integer from batch/preview). Missing version428, stale412, invalid input400, business/duplicate conflict409, hidden foreign resources404. Idempotent replay with the same inputs precedes stale-version validation but follows current authorization. Actual quantity must match the approved request; cancel/re-request if it changes. Each withdrawal has at most one lifetime intent; a cancelled intent cannot be replaced on that withdrawal.

revenueBdt is the actual total sale price, not a price forecast; averageSellingPriceBdtPerKg is the derived six-decimal average. Transport and other expenses must be explicit, including explicit zero. Revenue is separate from warehouse cash receipts and outstanding invoices. No unrealized forecast is fabricated (unrealizedProfitBdt=null). Issued owner-level handling fees have no approved per-batch/release allocation rule: disclose unallocatedOwnerHandlingBdt, profitBeforeUnallocatedHandlingBdt and costCompleteness=HANDLING_ALLOCATION_PENDING; realizedProfitBdt=null until allocation policy is resolved. The disclosed owner fee is contextual, never summed or deducted once per sale. With no such fees, profit uses COMPLETE_RECORDED_COSTS, which describes recorded inputs rather than independently audited expenses.

Release closes the old remaining quantity's segment and retains it as unbilled; an assigned manager later invoices closed unclaimed segments and any new tail exactly once, including after full withdrawal. Full withdrawal is represented by remaining quantity zero. Outstanding payment does not block release under the approved policy. Physical disposal/loss, refunds/voids and automatic scheduling remain unsupported; observations still never deduct stock.

## Phase09 implementation - UNVERIFIED, acceptance deferred to Phase12

Base /api/v1; existing session, active-account, CSRF, CORS and DTO allowlists remain. All persistent mutations require Idempotency-Key. Only SYSTEM_ADMIN creates/retracts trusted observations, creates market identities, imports CSV or requests evaluation. Active authenticated users read shared market data and generate forecasts. Inventory projections require the owning customer or currently assigned warehouse manager; staff/admin have no implicit private-finance access. Market metadata is shared, not private inventory.

| Endpoint | Inputs / purpose |
| --- | --- |
| GET /markets; POST /markets; GET /markets/{id} | GET district/page/size; POST {name,location,district}, normalized to lowercase; immutable market identity |
| POST /market-prices; GET /market-prices/{id} | {productId,marketId,priceType,provenance,observedOn,priceBdt,unit,source,sourceReference,verified} |
| GET /market-prices | Required productId,marketId,priceType,provenance,from,to; optional includeRetracted=false,page=0,size=20 (max100) |
| POST /market-prices/{id}/retract | {reason}; attributed retraction retains old values, permits a corrected replacement at that date |
| POST /market-prices/import | multipart/form-data file; CSRF must be sent in header; UTF-8, max1MiB/1000 rows |
| GET /market-prices/imports/{id} | Administrator-only accepted/rejected counts, row errors and content SHA256; raw upload is not retained |
| GET /market-analysis | Same required series filters/from/to; observed chart series plus averages, extrema, changes and volatility; max3660 observations |
| POST /forecasts | {productId,marketId,priceType,provenance,cutoff,horizonDays,windowDays,algorithm,maximumRatio} |
| GET /forecasts; GET /forecasts/{id} | List requires productId,marketId,priceType,provenance with page/size; immutable history and input IDs/retraction warnings |
| POST /forecast-evaluations?from=YYYY-MM-DD | Same forecast configuration body; actual-only chronological algorithm evaluation, max730 observations; no evaluation was executed in Phase09 |
| POST /batches/{id}/profit-projection | {forecastId,transportBdt,handlingBdt,otherCostBdt,maxQualityAgeHours,maxMarketAgeDays}; read-only, no receipt/key required |

priceType is WHOLESALE or RETAIL; provenance ACTUAL or SIMULATED is always explicit. Actual records require verified=true, an administrator's source attestation rather than independent source verification. Dates are ISO dates1900..today in Asia/Dhaka. Sources/references are mandatory; no invented datasets or external collection are supplied. Prices normalize to BDT/KG at scale6 (KG unchanged; GRAM multiplied1000; TONNE divided1000, HALF_UP scale6), positive and <=1000000 BDT/kg. Responses use decimal strings and BDT/KG labels. One active date per product/market/type/provenance prevents ambiguous daily inputs. Historical labels may coexist with ACTUAL/SIMULATED.

CSV header (exact, ten unquoted fields; no embedded commas or multiline/quoted fields):

```text
productId,marketId,observedOn,priceBdt,unit,priceType,provenance,source,sourceReference,verified
```

UUIDs map only to existing products/market locations; unknown mappings are rejected per row. verified is true/false. Valid rows, rejection results, audit and idempotent receipt commit in one transaction; malformed headers/encoding/limits or database failures abort the import. Duplicate rows are rejected, including duplicates earlier in the same file.

Algorithm values: SIMPLE_MOVING_AVERAGE, WEIGHTED_MOVING_AVERAGE, LINEAR_REGRESSION. Horizon7/14/30 calendar days after cutoff, window3..365 and >=horizon. Require a complete consecutive daily window ending on cutoff; reject missing/irregular/duplicate dates rather than filling observations. maximumRatio must be >1 and <=10: reject forecasts outside latestPrice/ratio..latestPrice*ratio or outside positive supported price bounds. This is an explicit numerical guard, not a validated economic plausibility model. Insufficient data returns status=INSUFFICIENT_DATA and forecastCreated=false; successful records retain NOT_EVALUATED and UNVERIFIED_PENDING_PHASE12. Historical-cutoff forecasts are generated now and never represented as predictions issued in the past.

Trend direction uses first-to-last sign (exact equality=STABLE); percentage change uses first price; volatility is population standard deviation of observed price levels, not annualized return volatility. Means weight observations equally. SMA/WMA produce flat horizon estimates; WMA weights oldest1..newestN. OLS uses elapsed calendar-day x and price y. Evaluation refits with training dates <=target-horizon, requires an observation exactly on that cutoff, skips insufficient folds, and computes MAE/RMSE and MAPE excluding zero actuals. It evaluates the algorithm retrospectively, not historical issuance accuracy; metrics are returned only on explicit request and do not overwrite forecast history. No measured accuracy is claimed.

Projection compares observed-price sale now with forecast-price sale at target Dhaka midnight, using actual remaining quantity/cost pools and pinned-rate billing. It separates accrued storage and additional future storage. Explicit cost zeros are accepted; missing costs/freshness limits, missing/stale or adverse quality, unresolved owner-fee allocation, retracted/simulated forecast inputs or unsuitable shelf-life dates return INCOMPLETE_ANALYSIS. Quality age1..168hours and market age0..30days are caller-declared freshness limits, not agricultural safety rules. Same supplied transport/handling/other expenses apply to both scenarios; payments are not another copy of storage expense. Results are potential estimates, never realized profit or guaranteed returns; they never execute a withdrawal or sale.

## Phase10 advisor API - implemented, UNVERIFIED pending Phase12

Session/CSRF/CORS and fresh account checks remain. Only the owning customer or active assigned warehouse manager may generate/read batch advice, history or financial context. Admin/staff have no implicit private-finance access. GET /ai/availability is authenticated and returns safe configuration status, provider/model and bounds, never a key or prompt.

- POST /batches/{id}/recommendations: Idempotency-Key and JSON {forecastIds,transportBdt,handlingBdt,otherCostBdt,partialSaleKg?,partialAdditionalExpenseBdt?,maxQualityAgeHours?,maxMarketAgeDays?,language?}. Supply up to3 distinct existing ACTUAL forecasts for the same product/market/price type, cutoff today and supported target horizons7/14/30 days. Empty/missing forecastIds produce explicit insufficient-data advice, not invented forecasts. Expenses require explicit values including zero; absent expenses produce insufficient data. Optional partial scenarios require a positive quantity below remaining stock and explicit additional combined-sale expense. Freshness defaults24hours/1day and is bounded1..24hours/0..7days. language=en or bn, otherwise configured default.
- GET /batches/{id}/recommendations/latest and GET /batches/{id}/recommendations?page=0&size=20 (max100): historical advice with isCurrent, source/status, review period, scenarios and limitations.
- GET /recommendations/{id}: structured action, scenario_id, review_on, partial_kg, bilingual explanation, reasonCodes, context reference, generation/expiry, configured provider/model, origin and provider_status.
- GET /recommendations/{id}/context: authorized minimized supporting facts, forecast references and current/stale indication.

origin is AI_GENERATED, LOCAL_RULE_BASED or INSUFFICIENT_DATA; provider_status separately distinguishes PROVIDER_OK, DISABLED, MISSING_OR_INVALID_KEY, MODEL_NOT_CONFIGURED, transient/authentication/invalid-response failures, DATA_INSUFFICIENT and STALE_CONTEXT. Local output never impersonates Gemini. Model metadata describes the configured model when enabled/configured, or local-rules-v1 otherwise; origin/status determines whether any AI output was accepted. All records remain UNVERIFIED_PENDING_PHASE12.

Gemini returns only action/scenarioId/reviewOn/partialQuantityKg/reasonCodes in strict JSON. Java rejects unknown/duplicate fields, unsupported actions/reasons/scenarios, quantities or dates; monetary fields and arbitrary prose are not accepted. Java renders reason codes in English/Bangla and attaches its own financial scenarios. Context-selected reasons must match validated facts. Unsafe/spoiled/expired goods permit no sale recommendation; WITHDRAW means seek a separately authorized warehouse review, never automatic release/disposal. HOLD review dates cannot exceed configured review/target dates.

Current-sale/hold/partial outcomes are estimated potential profit, separate from realized sales. Partial scenario includes all existing remaining product/accrued cost plus additional pinned-rate billing only for held quantity, rounded revenues for each portion and explicit additional expense. Unsupported horizons/quality/costs are disclosed and skipped. No future-price guarantee, inferred safe agricultural defaults or unmodeled shrinkage estimate is supplied.

Equivalent valid advice is reused only for matching canonical request, complete financial/quality/market context, provider configuration/language and TTL; changing cents of accrued cost can invalidate the cache. Expired/changed contexts remain readable as historical, isCurrent=false. Concurrent equivalent generations return409 while pending. Hourly actor and daily global attempt/reserved-token limits return429; quotas reserve the worst-case bounded retry usage before network calls. No database write lock spans provider HTTP. Reauthorization, session revision and context checks occur before saving; changed inputs yield nonactionable STALE_CONTEXT. Crashed pending work expires; an abandoned idempotency key requires a new key. Provider calls cannot be guaranteed exactly once after process/network failure; conservative reservations are not a billing meter.


## Phase12 personal Gemini configuration

Authenticated owner-only `/api/v1/me/ai-settings`: GET returns configured/masked status, server model/provider, last successful connection time and flags; PUT accepts only `{ "apiKey": "..." }` (16–512 permitted key characters); DELETE clears ciphertext and increments revision. POST `/api/v1/me/ai-settings/test` explicitly tests the saved personal credential using a small bounded request. Mutations require CSRF; settings are available to active farmers, traders, managers and administrators, not warehouse staff. No user ID or provider endpoint is accepted. No response, audit or idempotency receipt contains the key.

`connectionResult` reports the attempt; `lastStatus` is persisted only if its credential revision is still current. Statuses include CONNECTED, PROVIDER_AUTHENTICATION_FAILED, PROVIDER_RATE_LIMITED, timeout/unavailable/invalid-response and DISABLED. Five connection attempts per owner/hour and combined global daily request/reserved-token quotas prevent unbounded testing. Advice caches include owner and credential revision. A changed credential invalidates previous current recommendations without erasing history. Network calls run outside write transactions; authentication revision and current context are checked afterward.

Personal credentials take precedence. Deployment fallback additionally requires `STOCKPILOT_AI_DEPLOYMENT_FALLBACK_ENABLED=true` and enabled deployment credentials; the default remains local rules. `STOCKPILOT_AI_PERSONAL_ENABLED=false` disables personal provider calls. A test-only loopback mock endpoint is honored only under the test profile. Production transport uses the fixed official Google HTTPS endpoint.

Historical V008 recommendation verification labels are retained as immutable storage history. The Phase12 execution record documents software verification; these labels never certify real-world forecast accuracy or live provider availability.

Advisor responses expose `financialAsOf` for the saved financial snapshot. Elapsed storage billing is calculated at that time when validating the saved recommendation; clock ticks alone do not invalidate it. Fresh authorization, stock, quality, market, expense state, credential revision and TTL are still checked. Ordinary new profit projections continue to use the current time. No billing record is changed by advice.


## V3 extension

All `/api/v1/v3/**` routes require the existing authenticated session and CSRF for writes. Mutation routes require `Idempotency-Key`; unknown input fields are rejected. Current account/ownership/assignment checks precede replay and run inside IMMEDIATE transactions. Decimal inputs are strings, money is BDT, quantity is kg. Optional measurements/expenses remain null.

| Route suffix under `/v3` | Behavior |
| --- | --- |
| GET `/workspace`, `/owned-units` | Explicit owned warehouses and their active units; no automatic manager ownership. |
| GET/POST `/locations`; PUT `/locations/{id}` | Own personal locations; occupied locations cannot be deactivated or reduced below occupancy. |
| GET/POST `/stocks`; GET `/stocks/{id}` | Paged owned stock and coherent product detail/history; registration records an opening movement. |
| POST `/stocks/{id}/conditions`, `/expenses`, `/cost-attestation`, `/sales` | Append observations/expenses; explicitly confirm remaining-stock costs; atomic, idempotent partial/full direct sale. Reported spoilage/smell/pests block sales pending a new physical assessment. |
| GET `/product-summary` | Directly managed product quantities, investment, revenue and realized result; incomplete sale costs keep aggregate profit unknown. |
| POST `/stocks/{id}/projection`, `/market-comparison` | Saved Java sell-now/later and 2–5 market comparisons. Partial quantity supported; missing/stale data is not ranked as complete. |
| POST `/storage-comparison` | Saved personal-versus-registered-unit estimate; known rates/expenses, capacity and compatibility with explicit limitations. |
| POST `/warehouses/{id}/ownership` | Administrator grants explicit ownership to a currently assigned active manager; no role replacement or automatic grant. |
| GET `/warehouses/{id}/business`; POST `/warehouses/{id}/expenses` | Owned warehouse receipts, issued bills, paid operating expenses, operational counts and active-unit occupancy. |
| GET/POST `/guidance/{type}/{id}` | Own authorized history or explicit generation. Types: OWNED, WAREHOUSE_BATCH, BUSINESS, STORAGE_COMPARISON. Language en/bn; predefined purposes only. Selling/market interpretation requires an owned saved Java projection. |
| POST `/alerts/evaluate` | Bounded deterministic on-demand alerts, deduplicated per subject/condition; retained alert history is not a real-time safety assessment. |

`CatalogService.saveUnit` additionally permits an explicit owner/assigned manager to create or edit active units in their own warehouse. Administrator-only catalog privileges remain elsewhere; deactivation and historical environment restrictions are retained. Combined occupancy includes owned inventory and registered customer batches.

Guidance snapshots are reserved transactionally, called outside the database transaction, and reauthorized/revalidated before saving. Shared hourly/daily quotas include old advisor jobs, new guidance jobs and connection tests. Timeouts, retries, output bounds, cache and personal encrypted credentials reuse existing infrastructure. Invalid/unsafe output and unavailable providers never create fabricated local care tips. No customer identities/credentials are included in care prompts; financial comparisons are supplied by Java.


## V5 market intelligence — implemented

Under `/api/v1/v5` (Android bridge: `/v5`), active authenticated accounts can read `GET /catalog/{products|product-categories|markets}` and individual records. Catalog search accepts English/Bangla names or IDs; `page`/`size` bound results. Administrators create/update using POST/PUT, including `nameEn`, optional `nameBn`, regions and active state. `metadataOnly=true` changes display metadata while preserving historical domain definitions. Administrator market/product/category screens retain original status restrictions. Mutation keys protect retries.

- GET `/reporting`: own representative assignments/history and record-backed daily counts; administrator view covers all reports. Latest 1000 reports are bounded and locally paged/filterable; older audit events remain retained by ID.
- GET `/previous?marketId=...&observedOn=...`: assigned-market previous available prices; demo fallback is explicitly SIMULATED, never copied into new entry fields.
- POST `/assignments`: administrator-only `representativeId`, `marketId`, `active`; many-to-many, audited. Current active role and assignment are rechecked transactionally before every reporting mutation and replay.
- POST `/reports/draft` or `/reports/publish`: `marketId`, `observedOn`, and up to 200 rows (`productId`, `priceType`, `priceBdtPerKg`, availability, optional sourceNote/reason/corrects/draft id). Returns separate saved rows/errors; blank/unavailable values never become zero prices. Drafts do not enter market series.
- POST `/review/{id}`: administrator VERIFY/REJECT plus reason. GET `/history/{id}`: attributed immutable reporting events for administrator/submitter. A candidate cannot silently overwrite another effective report; review retracts the previous effective observation and retains both values.

Reported observations retain existing ACTUAL provenance with independent UNREVIEWED/VERIFIED status and demo context. Generated SIMULATED data has no eligible reporting review record. Verification is administrator review, not independent live-market confirmation. Published values and original timestamps are retained. Anomaly confirmation requires a reason; the web threshold is `stockpilot.market.anomaly-threshold` (default 0.5 relative change), supplied to the same framework-independent Java validator used natively. Android reads `anomalyThreshold` from its bundled `market-v5-catalog.json`; configure that asset before building the APK. Forecast requests explicitly select ACTUAL or SIMULATED; input source/review context accompanies results and relevant AI context. Existing web CSV import remains; Android offers native entry only.

V6: `GET /v4/market-prices` defaults to `provenance=AUTO`, selecting an eligible ACTUAL series per product before falling back to SIMULATED. Java returns direction/changeBdt/changePercent; fewer than two observations means unavailable. `GET /v4/market-comparisons?productId=…&priceType=WHOLESALE` applies the same selection independently per market. Series/forecast APIs continue to require one explicit provenance. MARKET_ADMIN manages markets, reporting and representative accounts only; system administration remains separate.
