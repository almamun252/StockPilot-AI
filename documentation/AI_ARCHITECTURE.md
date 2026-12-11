# Market forecasting and AI architecture

Status: **Phases09/10 implemented but unverified; acceptance deferred to Phase12.** The sections below retain the earlier design baseline; the Phase10 implementation section records current behavior and limits. AI is optional interpretation, and Java owns all authoritative financial calculations.

## Separate stages

1. `MarketDataProvider.fetchPrices(product, market, dates)` acquires records from CSV first and a licensed Bangladesh market source later. Provider supplies source/license metadata; import validates product, BDT/kg normalization, dates, bounds, duplicates, and provenance.
2. Historical validation creates an ordered daily series for one product/market/provenance. ACTUAL means observed; SIMULATED means synthetic. Historical is a temporal label, not a competing provenance category. Forecast outputs live in a separate table and are labeled PREDICTED/FORECAST with method/as-of/target dates. Never promote simulated history into live actual advice.
3. `PriceForecastingStrategy.forecast(series, targetDate)` returns a Java `PriceForecast` or throws a specific `InsufficientMarketDataException`, translated by the application into an insufficient-data result without storing a fake forecast. No provider/HTTP dependency.
4. `ProfitAnalysisService.analyze(batch, forecast, transportCost)` computes revenue/cost/profit scenarios with `BigDecimal`. An overload defaults transport to explicitly labeled zero only when the user accepts the estimate assumption; do not silently omit a known expense.
5. `RecommendationService` combines validated scenarios, shelf-life/quality risks, and explicit unknown inputs. `AIProvider.recommend(RecommendationContext)` interprets facts into a structured action/explanation. `GeminiProvider` implements the port; future adapters replace it without changing rules.
6. Validate output and display advice; explicit user and staff operations execute any transaction through normal authorization. AI receives no repository/mutation interface.

## Understandable baseline: seven-day moving average

Use the mean of the latest7 **consecutive observed daily prices**, ending at the selected as-of date, with one canonical source per series; do not blend sources silently. Horizon1–7 days uses a flat moving-average baseline (same mean for each target), explicitly labeled a baseline, with no claimed trend/seasonal intelligence. Product/market/source/provenance must match. Reject future observations, gaps, invalid units/prices, mixed provenance, and actual advice whose latest date is older than2 Dhaka business days. Historical backtests may use older as-of dates but are labeled historical analysis, not current advice.

Require at least14 consecutive observations: latest7 for projection plus at least7 rolling one-day backtest origins (each using only its preceding7 prices). Persist sample count, selected record IDs, strategy version `MA7_V1`, as-of/target dates, and mean absolute error. `MAE = mean(abs(predicted - actual))`; Java exact decimal arithmetic for prices, rate storage rounded HALF_UP to 6 BDT decimals. A descriptive uncertainty band `max(0, forecast - MAE)` to `forecast + MAE` may be displayed as historical error context, **not a calibrated confidence interval**. Error cannot guarantee future outcomes. Compare against last-observed-price naive baseline before claiming useful predictive performance.

Seasonal demand, weather, quality and shelf-life may be passed as separately sourced context. The baseline does not infer them. Without a validated seasonal series, mark seasonality/demand UNKNOWN; without cost/quality inputs, do not fabricate profit or actionable advice. Future forecasting strategies require evaluated improvement rather than an unnecessary algorithm hierarchy; the strategy interface is justified by baseline/backtest substitution and future evaluated alternatives.

## Inputs and deterministic finance

Context includes batch version, available quantity, product, initial cost basis, allocated/estimated storage and handling costs, transport/other costs, current observed price and source/date, forecast/MAE/input provenance, latest condition, expiry/remaining shelf life, and demand/seasonal facts or UNKNOWN flags. Require a condition inspection <=24 hours old for actionable advice; expired/SPOILED stock cannot be recommended for food sale. Risk warnings do not change stock.

`revenueScenario = quantityKg * priceBdtPerKg`; `netScenario = revenueScenario - initialCostBasis - storageCost - transportCost - otherKnownCosts`. Round final money once using agreed billing/finance rules. Compare horizons using incremental storage/transport assumptions and remaining shelf life; report unmodeled quality/loss/market risk. No profit guarantee and no financial advice claim beyond this application's labeled scenarios.

## Provider output and safe fallback

Request structured `{action, suggestedQuantityKg?, explanation, risks[]}` with six allowed actions: SELL_NOW, HOLD, PARTIAL_SELL, SELL_URGENTLY, WITHDRAW, INSUFFICIENT_DATA. Java verifies enum, text lengths, no invented numeric price/profit claims, `0 < partial quantity < available`, shelf-life constraints on hold, and context version/freshness. Treat provider recommendations as untrusted. An explanation contradicting supplied facts is rejected; rule-based bounds take priority. Preserve a sanitized input snapshot and provider/model/status, not secrets.

| Condition | Outcome/status | Display behavior |
| --- | --- | --- |
| Inadequate/stale/mixed data or missing necessary costs/condition | INSUFFICIENT_DATA / DATA_INSUFFICIENT | Explain missing data; optional safe independently computed figures clearly partial |
| Timeout/quota/auth/network/provider disabled | INSUFFICIENT_DATA / PROVIDER_UNAVAILABLE | Show deterministic forecast/scenarios if valid and explicit provider unavailability; do not masquerade as AI advice |
| Invalid action/quantity/schema/factual contradiction | INSUFFICIENT_DATA / INVALID_RESPONSE | Record safe diagnostic; no fabricated recommendation |
| Valid structured response | Allowed action / PROVIDER_OK | Explain assumptions, risk, as-of time, and stale indicator; still no automatic operation |

Plan10-second timeout and at most one retry for retryable transient errors, bounded per-user quotas and no retries for invalid/auth requests. Never hold a database write lock during provider calls. Snapshot first, call outside transaction, then save advice with captured batch version. If version/inputs have changed, mark stale on read and block its use as current evidence; recommendations never authorize mutations regardless.

Gemini model/SDK, privacy approval, source licenses, evaluated data window/horizon thresholds, quotas/cost limits and retention remain implementation/deployment decisions. Initial numeric freshness/window choices above are explicit design defaults requiring later validation, not empirical performance claims.

## Phase10 implemented provider boundary - UNVERIFIED

Current implementation supersedes the earlier planning-only provider sections. Phase09 supplies three Java forecasting algorithms and deterministic projections but remains unverified. Phase10 adds GeminiProvider, AISettings, AdvisorContext/AdvisorDecision, AdvisorProvider, AIRecommendationService, AdvisorContextBuilder and MarketAdvisorService. AdvisorProvider extends the existing AIProvider interface with a richer overload; its historical RecommendationContext overload explicitly returns insufficient data. This preserves the original Phase03 AIRecommendation restriction and all protected academic source instead of hiding persistence/network concerns in the core.

Official documentation consulted2026-12-11: [generateContent reference](https://aistudio.google.com/api-reference/generate-content), [structured outputs](https://aistudio.google.com/docs/structured-output), [API-key authentication](https://aistudio.google.com/docs/api-key). The Java HTTP adapter posts to https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent with x-goog-api-key, systemInstruction/contents and generationConfig containing responseMimeType=application/json, responseJsonSchema, maxOutputTokens and one candidate. Only a STOP-completed structured candidate is accepted; thought text is excluded. Model is externally configured (no default model), must support generateContent JSON-schema output and remains subject to provider availability/Phase12 compatibility verification. No additional provider, live call, external market collector or model discovery call was performed.

AI selects validated scenarios and factual reason codes; it cannot author authoritative financial amounts or free-form prose. Strict schema, duplicate-field detection and Java action/quantity/date/fact checks reject fabricated financial fields and malformed responses. English/Bangla explanations are trusted templates for selected reasons; this deliberately limits narrative flexibility and prevents unvalidated financial claims. Java compares sell-now, available7/14/30-day holds and optional partial-now/remaining-later scenarios. Product configured requirements, stock/expiry, observed price/date/history/trends/volatility, forecast algorithm/target, cost pools/projected storage, conditions/review dates and potential outcomes are minimized into an allowlisted snapshot. No customer/product names, contact details, authentication data, source free text, internal owner/batch/forecast UUIDs or secrets are sent to Gemini.

Unsafe/spoiled/expired goods cannot receive sale/hold advice. Missing/adverse/stale quality or required costs yield insufficient data; unsafe goods receive an explicit local no-sale/warehouse-review result. With sufficient inputs, disabled/missing-key/provider errors use a clearly labeled local rule choosing the strongest supported potential-profit scenario (ties prefer sell-now), never a guarantee. Imported text is never treated as instructions. Future provider replacements implement the same extended interface; no OpenAI/Claude adapter is added.

Network safeguards: fixed HTTPS host, no redirects, bounded20KB request/64KB response, configured whole-call/connect timeout, bounded retries only for timeout/network and429/500/502/503/504. Authentication/request/schema failures are not retried. Prompt or provider bodies and raw exceptions are never logged/persisted. Provider requests happen outside write transactions; changed context/permissions/revision is rejected or marked stale before result persistence. Cache validity requires identical facts/expenses/forecasts/language/configuration, live freshness and TTL. Failed/local results cache at most60seconds; accepted AI results use configured TTL. All AI output is advisory; no mutation service is exposed to the adapter.

Configuration is read from process environment or equivalent Spring external properties; root .env.example is illustrative and is not automatically loaded:

| Variable | Default / bounds |
| --- | --- |
| STOCKPILOT_AI_ENABLED | false |
| STOCKPILOT_AI_PROVIDER | gemini; unsupported names return local fallback |
| GEMINI_API_KEY | empty; never requested during implementation |
| STOCKPILOT_AI_MODEL | empty; operator chooses a supported JSON-output model |
| STOCKPILOT_AI_LANGUAGE | en; en/bn |
| STOCKPILOT_AI_TIMEOUT_SECONDS |10;1..30 |
| STOCKPILOT_AI_MAX_OUTPUT_TOKENS |1024;128..4096 |
| STOCKPILOT_AI_RETRY_ATTEMPTS |1;0..2 additional attempts |
| STOCKPILOT_AI_USER_HOURLY_REQUESTS |10;1..100 new jobs per actor, including local jobs |
| STOCKPILOT_AI_GLOBAL_DAILY_REQUESTS |100;1..10000 reserved external attempts per Dhaka day |
| STOCKPILOT_AI_DAILY_TOKEN_BUDGET |1000000;1000..100000000 conservative reserved tokens |
| STOCKPILOT_AI_CACHE_SECONDS |300;30..900 for accepted AI results |

Each eligible external job reserves (20000 + maximumOutputTokens + 2048)*(retryAttempts+1) tokens and every allowed attempt before calling. This is an intentionally conservative input/output allowance, not measured tokens or guaranteed provider spend. Quotas and pending coalescing are SQLite-backed across restarts. Settings changes and cost accrual can invalidate cache; old advice stays immutable and displays current/stale status. Existing .env/private-property/cache/database ignore rules remain; no private configuration file was created. Complete security, concurrency, bilingual rendering, provider compatibility, SQL migrations and scenario correctness are deferred to Phase12; academic reconciliation remains Phase13.
