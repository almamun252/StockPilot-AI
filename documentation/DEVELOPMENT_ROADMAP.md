# Development roadmap

Complete one phase at a time. User approval is required before moving beyond Phase 01 and at subsequent phase transitions. Scope descriptions below are plans, not authorization or implementation claims.

| Phase | Name | Planned outcome | Status |
| --- | --- | --- | --- |
| 01 | Project Initialization and Documentation | Inspect tools/repository, initialize folders/Git, establish instructions and baseline documentation | Completed 2026-12-10 |
| 02 | System Architecture and Database Design | Domain boundaries, role matrix, lifecycle, schema, invariants, transaction rules, syllabus/CLO mapping, and dependency strategy | Completed 2026-12-10 (design only) |
| 03 | Core Java OOP Implementation | Readable framework-independent core,78 passing tests, runnable console scenarios and actual academic evidence | Completed 2026-12-10 |
| 04 | Authentication and User Management | Session-based account APIs | Complete; user-executed121 tests and smoke2026-12-10 |
| 05 | Product and Warehouse Management | Persistent catalogs/facilities/units/rates/compatibility | Complete2026-12-11;174 tests and smokes pass |
| 06 | Stock Deposit and Inventory Management | Persistent intake/deposit/inventory and capacity | Complete2026-12-11;217 tests and three smokes pass |
| 07 | Storage Billing and Quality Monitoring | Implement agreed charging rules, condition assessment, and risk monitoring | Not started |
| 08 | Stock Withdrawal and Sales Management | Implement partial/full releases and sales with billing/history consistency | Not started |
| 09 | Market Data and Price Forecasting | Implement provenance-aware collection and independently evaluated forecasting | Not started |
| 10 | AI Integration and Profit Optimization | Implement provider boundary, Gemini adapter, validated advice, and deterministic financial scenarios | Not started |
| 11 | Frontend and Professional Dashboard | Build React/TypeScript UI and charts backed by Java REST endpoints | Not started |
| 12 | Integration, Testing, and Bug Fixing | Verify end-to-end behavior, permissions, integrity, concurrency, and failure handling | Not started |
| 13 | Academic Documentation and University Presentation | Complete concept evidence, diagrams, demo materials, and university presentation | Not started |

## Gates

- Phases02/03 were approved. Phase04 is explicitly authorized but incomplete pending approved-runtime verification. Phase05 was explicitly authorized and completed; Phase06 requires separate approval.
- Phase 03 build setup is complete: pinned Maven Wrapper, release21 and JUnit 5. Actual source/test evidence is maintained; separate Java 21 runtime verification and the Java GUI/rubric decision remain pending.
- Before each phase is called complete: review its deliverables, run relevant checks/tests when code exists, record evidence/limits, update progress and concept mapping, and identify remaining requirements.
- Tool installation and dependency setup must occur in an explicitly authorized later setup task; Phase 01 only reports their status.
- No production deployment, external communications, provider calls, or automatic trades are implied by this roadmap.

## Academic work in every phase

Apply all mandatory academic Java rules in `AGENTS.md` throughout subsequent phases. Approved architecture planning must preserve a simple framework-independent console demonstration boundary; choose its concrete package/path later. During Java implementation, introduce explicit meaningful OOP, short English concept-purpose comments, relevant tests, and runnable examples calling actual domain classes together.

Maintain the six documents in `documentation/academic/` alongside source changes rather than postponing explanations until Phase 13. For each implemented concept record source path, class/method names, implementation, rationale, business purpose, simple viva explanation, and questions with answers. At every phase gate review readability, traceability, UML, business explanations, and demonstration evidence. If a phase changes no Java, review academic accuracy and record whether updates were needed.

Phase13 consolidates growing source/test evidence and rehearses the complete application presentation/viva. Phase 03 already covers25 explicit lecture topics through actual core source; complete course validation still needs the Java GUI/rubric decision and final review. Phase 03 completion does not authorize Phase 04.
