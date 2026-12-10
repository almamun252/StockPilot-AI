# Business workflows and calculation policies

This is the **complete target workflow design**. Phase 03 implements/tests its framework-independent stock/capacity, billing and sale-allocation core, as explained in [actual business logic](academic/BUSINESS_LOGIC_EXPLANATION.md). Production authentication and catalog/facility persistence are implemented and tested in Phases04/05. Production stock transactions, invoice VOID/refunds, batch-linked handling allocation, quality automation, live data/forecasting/AI and reporting/UI remain planned. Initial context: Bangladesh, BDT, kg with gram precision, Asia/Dhaka. Security/persistence integration remains in its approved later phases.

## End-to-end workflows

| # | Workflow | Planned steps and guarantees |
| --- | --- | --- |
| 1 | Registration/authentication | Public users register only Farmer/Trader, provide matching profile, and receive pending status; admin activates after review. Password is encoded by backend. Login creates rotated server session; authorization checks role plus ownership/facility assignment on each request. Privileged roles are provisioned by admin, never self-selected. |
| 2 | Storage request | Active owner submits product, warehouse, quantity, and subtype origin details; Farmer supplies harvest/own-produce declaration, Trader supplies supplier/lot reference. Backend validates and records SUBMITTED. No capacity is reserved yet. |
| 3 | Inspection/approval | Assigned staff append intake inspection; manager reviews latest acceptable inspection and approves/rejects with reason. Recheck condition at physical receipt. Approval alone does not guarantee capacity. Owner may cancel before deposit. |
| 4 | Deposit/allocation | Assigned staff choose compatible active unit in requested warehouse and effective immutable rate. In one write transaction recheck approval, actual accepted quantity <= requested, condition, capacity, and duplicate request. Create deposit and batch, DEPOSIT movement, audit, and idempotency result; change request to DEPOSITED. |
| 5 | Batch tracking | Batch ownership/product follow request, never warehouse operator. Different owners' identical products remain separate batches. Remaining quantity starts at accepted intake, movements and projection agree; unit occupancy sums remaining batches. |
| 6 | Storage billing | Close contiguous quantity/time segments at billing cutoffs or releases, calculate snapshot-based charge, create invoice items, and advance billed_until atomically. Estimates are not issued charges. See billing rules below. |
| 7 | Quality/risk | Assigned staff append inspections; shelf/condition risk service produces in-app notifications. Spoiled/expired goods are excluded from sale recommendations; controlled physical withdrawal remains possible. No silent stock deduction for deterioration; a later approved disposal workflow is required. |
| 8 | Historical prices | Authorized manager/admin imports licensed source records through provider interface; validate date, units, BDT, positive value, source and provenance. Reject duplicates/malformed data and future-dated observations. Simulated inputs stay segregated. |
| 9 | Forecasting | Select same product/market/provenance daily observations, validate sufficient history and freshness, run Java baseline and backtest, retain input record links and method version. Missing history yields an explicit unavailable result. |
| 10 | AI recommendation | Authorize owner/facility, snapshot batch version, compute costs/profit in Java, validate forecast and quality inputs, call provider outside DB write transaction, validate result, then store with captured version. Display stale if version/data changed; do not mutate stock. |
| 11 | Partial withdrawal | Owner submits batch quantity; assigned manager approves; staff execute. Recheck quantity at execution, bill old quantity through release time, create release/movement, decrement batch, increment version, and record audit/idempotency in one write transaction. |
| 12 | Full withdrawal | Same path with quantity equal to current remaining at execution. A request that exceeds changed remaining is rejected; no automatic resizing. Final charge closes batch; remaining=0 removes occupancy and stops future storage billing. |
| 13 | Sale recording | WAREHOUSE_DIRECT creates/executes an approved release and records sale atomically; AFTER_WITHDRAWAL references an existing release owned by seller and records only sale. Both modes track sold quantity against release so cumulative sales cannot exceed released quantity. |
| 14 | Inventory/billing updates | Only deposit/release use cases mutate quantity. Sales use releases; payments affect invoice balance only. Retry same actor/operation/key/hash returns previous result, changed hash conflicts. Roll back all local writes on failure. |
| 15 | Dashboard/reporting | Scoped read-only projections show owner inventory/costs/sales/profit or warehouse occupancy/storage revenue. Do not join invoice items/payments/sales in a way that multiplies sums. Paginate results; label estimates, outstanding balances, observed/forecast/simulated prices and as-of times. |

## States and transaction semantics

- Account: PENDING -> ACTIVE -> SUSPENDED (admin may reactivate after review).
- Request: SUBMITTED -> APPROVED or REJECTED or CANCELLED; APPROVED -> DEPOSITED or CANCELLED. Rejection/cancellation/deposit are terminal.
- Withdrawal: SUBMITTED -> APPROVED/REJECTED/CANCELLED; APPROVED -> EXECUTED/CANCELLED. A release exists only for EXECUTED. No reservations in the initial design; revalidate at execution.
- Invoice: DRAFT -> ISSUED or VOID; issued unpaid invoice may be voided only with manager reason and no payments, never silently reissued for the same charge. Draft deletion may cascade its items; issued invoices/items and referenced charges are immutable. Operational credit/refund design is deferred; do not use VOID to erase paid charges.
- Payment state is derived: UNPAID if no payments; PARTIALLY_PAID if `0 < paid < total`; PAID if equal. Overpayment rejected. Customer cash sale proceeds are distinct from warehouse receipts.
- Failed request leaves no partial mutations; retry of committed requests uses durable idempotency keys. Physical release is confirmed by authorized staff, not AI.

## Billing policy version 1 (design choice)

Rate snapshot stores BDT per kg per DAILY or MONTHLY_30_DAY period. A monthly rate is a fixed **30 elapsed days**, not calendar-month charging. Customer sees this basis explicitly. Daily = 86,400 seconds; monthly = 2,592,000 seconds; bill elapsed whole seconds, no started-day rounding or minimum duration. Business dates are Dhaka dates; instants are UTC. Deposit/release timestamps are server-assigned second-precision instants.

Each batch keeps its accepted immutable rate for its lifetime. New rate rows affect new deposits only; never rewrite old rate rows. GENERAL effective rate=base; COLD/REFRIGERATED=base+energy; VENTILATED=base+ventilation. Handling charges require explicit manager-approved description and amount; no hidden automatic fees. New equipment types would require new reviewed policies.

For each half-open segment `[start,end)` with constant remaining quantity:

`chargeBDT = quantityKg * effectiveRateBDTPerKgPerPeriod * elapsedSeconds / periodSeconds`

Use `BigDecimal` throughout, high-precision intermediate division (`MathContext.DECIMAL128`), and round each persisted charge once to 2 BDT decimals using `HALF_UP`. Invoice total is sum of already-rounded items. Billed-until cursor and nonoverlapping segments prevent duplicates. Segmentation can change total by paisa due to rounding; this explicit policy must be visible and tested. No Java `double` or SQLite REAL for money.

Before a release, bill **all old remaining quantity** up to the release instant, then reduce quantity; later intervals bill only the remainder. A billing cutoff at the same instant generates no zero-duration segment. Invoice each closed charge once, usually one owner/warehouse billing-run invoice; release-time charges can be immediately invoiced. Outstanding balances do not keep storage accruing after final release; initial policy allows release despite unpaid invoices with manager visibility, not silent debt waiver.

### Worked examples (synthetic)

- Deposit 1,000 kg on Dhaka Dec 1 at 00: 00, release 400 kg on Dec 4 at 00: 00, final 600 kg on Dec 6 at 00: 00, rate BDT 0.50/kg/day. First segment `1000 * .50 * 3 = 1500.00`; second `600 * .50 * 2 = 600.00`; total `2100.00` BDT. No charge after Dec 6. Quantity cost-attribution: 400 kg receives 40% of first segment =600.00; 600 kg receives remaining first segment 900.00 plus later600.00 =1500.00.
- Monthly rate BDT 12/kg/30 days, 100 kg, 15 elapsed days -> BDT600.00. This does not depend on month length.
- If a new BDT0.60 daily rate starts Dec3, this existing batch still bills at0.50. Only new deposits use0.60. No retroactive change.
- Invoice BDT2100.00, payment BDT1000.00 -> outstanding BDT1100.00. Revenue earned and cash received are separate reports.

## Sale linkage and profit attribution

One withdrawal/release covers one batch. Direct-sale execution releases exactly sale quantity and creates one linked sale within the same transaction. After-withdrawal recording can split a released lot into multiple sales. Sum all sales quantities per release <= released grams. A direct release has no second independent stock deduction. A sale record cannot reference a batch directly to bypass release accounting. Owner identity derives through release->batch->deposit->request, and Java checks the actor is entitled to record it.

Attribute initial batch cost pro-rata to released grams with a running residual assigned to the last release. Attribute storage accrued before each release among withdrawn and remaining quantities; maintain a deterministic chronological replay of charge segments and releases to avoid unrecorded hidden allocation state. Within a release, allocate these costs pro-rata to sales; final sale receives residual rounding. Unsold released goods retain their cost basis; do not report full batch cost as every sale's expense. Include billed and accrued costs irrespective of paid status, but do not count payments again as an expense.

`realizedProfit = salesRevenue - allocatedInitialCost - allocatedStorageCost - allocatedHandlingCost - transportCost - otherSaleCosts`

Warehouse storage/handling revenue comes from issued invoice items (net of voids); cash receipts come from payments; customer sales revenue comes from sales records. No brokerage or warehouse ownership of stored products is implied. Future profit is a scenario using labeled forecasts, never guaranteed realized revenue. Fees with no allocatable batch reference must be shown as owner-level costs until an explicit allocation policy is approved; do not silently allocate them to individual sales.

Voiding an unpaid invoice waives its items for outstanding balance and customer cost attribution; retain the underlying charge and audit as waived evidence and never invoice that charge again. Do not treat paid invoices as voidable or count waived charges as active storage costs. Handling items with a batch reference are allocated chronologically with that batch's costs; unassigned handling fees remain owner-level disclosed expenses.

## Deferred operations

Ownership transfer, batch transfers, spoilage/disposal deductions, paid-invoice refunds/credit notes, sale reversals, online payments, and multi-currency are outside the initial supported mutation set. Preserve history and reject unsupported corrections; extend through approved compensating workflows rather than editing immutable evidence.

## Phase05 configuration workflows (implemented)

1. Admin creates category/product and configured requirements, then warehouse/operator assignments and storage units. No inventory is created. Existing core constructors validate values.
2. Assigned active managers append effective-dated immutable rates for their own active facilities/units; no backdating or duplicate starts. Next start ends the prior effective interval. No invoice/payment is produced.
3. Authorized readers check compatibility via actual subtype dispatch. Capacity and operational state are separate; compatibility does not allocate/reserve stock.
4. Definition/status/assignment changes are transactionally authorized and audited with durable idempotency receipts. Referenced product definitions and unit environmental configuration are retained; occupied/history-bearing units cannot move and occupied facilities cannot deactivate.
5. Phase05 has empty physical storage. Future-reference test fixtures prove guards without implementing stock tables/workflows. See [verified tests and boundaries](PHASE05_COMPLETION_REPORT.md).

## Phase06 actual deposit and ownership lifecycle

1. Active Farmer/Trader submits own request; original quantity/origin data persists. No reservation.
2. Assigned staff/manager appends intake evidence; accepted received quantity cannot exceed requested quantity, cannot be SPOILED and must match configured temperature envelope. Manager approves only acceptable preceding evidence or rejects with a reason.
3. Owner may cancel SUBMITTED/APPROVED. Optional postapproval receiving confirmation is append-only and does not reset approval. Pinned approval evidence and latest physical receipt remain distinct.
4. Assigned operator gets deterministic eligible-unit suggestions; this changes no quantities. Physical deposit rechecks current state, ownership/account status, receipt, active configuration, compatibility, exact DB occupancy and applicable rate inside IMMEDIATE.
5. Real domain deposit/batch creation feeds atomic SQLite deposit/batch/movement/DEPOSITED event/audit/idempotency writes. Failure rolls back all; network replay does not repeat stock. Occupancy is SUM remaining grams.
6. Batch ownership derives from the original customer request. Separate receipts stay separate even for one customer/product; later rates affect only new intakes. Rate ID and billing cursor are retained, with no issued charge/invoice. Read scopes apply before grouping.

Request estimated cost is metadata; initialCostBdt at deposit explicitly describes the accepted quantity and is not silently prorated. No overage/split-deposit/transfer workflow is supported. [Tested transaction and limitations](PHASE06_COMPLETION_REPORT.md).
