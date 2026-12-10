# Project overview

## Identity and purpose

- Academic name: **Smart Storage and Market Prediction System**.
- Application brand: **StockPilot AI**.
- Purpose: help farmers and traders reduce losses, understand storage costs, and make better informed selling decisions while warehouse operators manage storage services.
- Academic purpose: demonstrate meaningful Java OOP in a realistic business application with independently testable domain logic.

## Users and ownership

| User | Intended responsibilities (permission details pending) |
| --- | --- |
| System Administrator | Manage platform users, roles, and configuration |
| Warehouse Manager | Manage assigned facilities, allocation, billing, and operational reports |
| Warehouse Staff | Perform permitted intake, inspection, inventory, and release operations |
| Farmer | Own deposited products and review own stock, charges, and advice |
| Trader | Own deposited products and review own stock, charges, and advice |

Product ownership is independent of warehouse ownership. Storing goods does not transfer ownership to an operator. A farmer or trader must not access another owner's inventory; staff access is scoped to assigned facilities. Phase 02 chooses one role per account, owner-confirmed sale decisions and assigned staff physical fulfillment; multi-role accounts remain a future extension.

## Intended lifecycle

1. Register an owner, a warehouse, and product definitions.
2. Validate and accept a deposit, allocate capacity, create a traceable batch, and record intake.
3. Monitor quantity, quality, remaining shelf life, accrued storage charges, and applicable risks.
4. Collect market observations separately from generating forecasts; calculate costs and potential net proceeds in Java.
5. Present advisory recommendations and explanations with freshness, uncertainty, and provenance.
6. Process an explicit authorized partial withdrawal, full withdrawal, or sale. Update stock, capacity, charges, and transaction history consistently.
7. Report remaining stock, billing, and transactions. Phase 02 links every sale to a physical release; later sale records never deduct already-released inventory again. Warehouse invoices/receipts remain separate from customer sales/profit.

## Intended business outcomes

- Traceable batch inventory, including partial movements and remaining balances.
- Transparent storage expenses and deterministic financial calculations.
- Market-informed decision support with explicit uncertainty and data limitations.
- Auditable operations without automated selling by AI.

These are objectives, not implemented capabilities. A recommendation is advisory and cannot guarantee future prices or profits.

## System boundaries

The React frontend presents data and requests operations through REST. Java handles all authoritative rules, validation, authorization, transactions, analysis, and AI provider access. SQLite provides local persistence behind backend adapters. Data collection, forecasting, and AI interpretation are separate responsibilities.

Current deliverables include approved design documents/SQL draft and Phase 03's plain Java core in backend-java,78 passing tests, five runnable synthetic console examples and actual academic evidence. Inventory/billing/release/sale behavior is verified locally; production API/authentication, persistence, frontend, live collection/AI and statistical forecasting remain unimplemented. Initial context is Bangladesh, BDT and Asia/Dhaka. [Current completion report](PHASE03_COMPLETION_REPORT.md).
