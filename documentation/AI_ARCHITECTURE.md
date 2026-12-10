# Market forecasting and AI architecture

Status: **full production pipeline planned**. Phase 03 implements only local CSV fixture input, a configured SIMULATED classroom scenario and an explicit unavailable-AI fallback; see the [current core report](PHASE03_COMPLETION_REPORT.md). No production statistical algorithm, live collection or external AI call exists. Planned forecasting is Java statistical code; AI is optional interpretation. Financial outputs remain deterministic Java calculations.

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
