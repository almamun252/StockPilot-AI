package bd.edu.diu.stockpilot.application.advisor;

import bd.edu.diu.stockpilot.advisor.AdvisorContext;
import bd.edu.diu.stockpilot.analysis.market.MarketAnalysis;
import bd.edu.diu.stockpilot.api.dto.*;
import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.application.inventory.IntakeService;
import bd.edu.diu.stockpilot.application.market.*;
import bd.edu.diu.stockpilot.application.operations.BatchDomainLoader;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.market.ProfitAnalysis;
import bd.edu.diu.stockpilot.domain.user.*;
import bd.edu.diu.stockpilot.repository.*;
import bd.edu.diu.stockpilot.service.BillingService;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** Minimization: no names, contacts, source text, credentials or owner identifiers leave Java. */
public final class AdvisorContextBuilder {
  private final AccountService accounts;
  private final IntakeService intake;
  private final CatalogRepository catalog;
  private final MarketRepository markets;
  private final StorageOperationsRepository storage;
  private final InventoryProfitProjectionService projections;
  private final BatchDomainLoader loader;
  private final Clock clock;
  private final boolean simulatedDemo;

  public AdvisorContextBuilder(
      AccountService accounts,
      IntakeService intake,
      CatalogRepository catalog,
      MarketRepository markets,
      StorageOperationsRepository storage,
      InventoryProfitProjectionService projections,
      BatchDomainLoader loader,
      Clock clock) {
    this(accounts, intake, catalog, markets, storage, projections, loader, clock, false);
  }

  public AdvisorContextBuilder(
      AccountService accounts,
      IntakeService intake,
      CatalogRepository catalog,
      MarketRepository markets,
      StorageOperationsRepository storage,
      InventoryProfitProjectionService projections,
      BatchDomainLoader loader,
      Clock clock,
      boolean simulatedDemo) {
    this.simulatedDemo = simulatedDemo;
    this.accounts = accounts;
    this.intake = intake;
    this.catalog = catalog;
    this.markets = markets;
    this.storage = storage;
    this.projections = projections;
    this.loader = loader;
    this.clock = clock;
  }

  public String owner(String actor, String batch) {
    User user = accounts.requireActive(actor).getUser();
    var b = intake.batch(actor, Checks.id(batch));
    var request = intake.request(actor, b.getRequestId());
    if (!(user instanceof Customer && actor.equals(request.getOwnerId()))
        && !(user instanceof WarehouseManager
            && catalog.assigned(request.getWarehouseId(), actor))) {
      throw new AccountException(AccountException.Kind.NOT_FOUND, "Advisor resource not found");
    }
    return request.getOwnerId();
  }

  private void optionalMoney(BigDecimal value) {
    if (value != null) {
      Checks.money(value);
    }
  }

  public AdvisorContext build(String actor, String batchId, AdvisorRequest body) {
    return build(actor, batchId, body, clock.instant());
  }

  public AdvisorContext build(
      String actor, String batchId, AdvisorRequest body, Instant financialAsOf) {
    owner(actor, batchId);
    var stored = intake.batch(actor, batchId);
    var request = intake.request(actor, stored.getRequestId());
    if (body.getForecastIds() == null
        || body.getForecastIds().size() > 3
        || new HashSet<>(body.getForecastIds()).size() != body.getForecastIds().size()) {
      throw new IllegalArgumentException("Supply up to3 distinct forecasts");
    }
    if (body.getMaxQualityAgeHours() == null
        || body.getMaxQualityAgeHours() < 1
        || body.getMaxQualityAgeHours() > 24
        || body.getMaxMarketAgeDays() == null
        || body.getMaxMarketAgeDays() < 0
        || body.getMaxMarketAgeDays() > 7) {
      throw new IllegalArgumentException("Advisor freshness bounds are1..24hours and0..7days");
    }
    optionalMoney(body.getTransportBdt());
    optionalMoney(body.getHandlingBdt());
    optionalMoney(body.getOtherCostBdt());
    optionalMoney(body.getPartialAdditionalExpenseBdt());
    BigDecimal part = body.getPartialSaleKg();
    if (part != null
        && (Checks.quantity(part).compareTo(stored.getRemainingKg()) >= 0
            || body.getPartialAdditionalExpenseBdt() == null)) {
      throw new IllegalArgumentException(
          "Partial scenario needs quantity below remaining stock and explicit additional"
              + " combined-sale expense");
    }
    LocalDate today = clock.instant().atZone(ZoneId.of("Asia/Dhaka")).toLocalDate();
    Map<String, Object> facts = new LinkedHashMap<>();
    facts.put("businessDate", today.toString());
    facts.put("batchVersion", stored.getVersion());
    facts.put("remainingKg", stored.getRemainingKg().toPlainString());
    facts.put("configuredExpiryOn", stored.getExpiresOn().toString());
    facts.put(
        "provenance",
        simulatedDemo
            ? "SIMULATED_DEMO_WITH_CALCULATED_FORECASTS"
            : "ACTUAL_OBSERVATIONS_WITH_CALCULATED_FORECASTS");
    List<String> limitations = new ArrayList<>();
    limitations.add("PHASE09_AND_PHASE10_UNVERIFIED");
    limitations.add("NO_GUARANTEED_PRICES_OR_PROFITS");
    if (simulatedDemo) {
      limitations.add("SYNTHETIC_DEMO_NOT_REAL_MARKET_DATA");
    }
    limitations.add("NO_UNMODELED_SHRINKAGE_ASSUMPTION");
    Map<String, Map<String, Object>> scenarios = new LinkedHashMap<>();
    scenarios.put("NO_SALE", Map.of("targetOn", today.toString()));
    Set<String> reasonCodes =
        new HashSet<>(Set.of("MARKET_UNCERTAINTY", "STORAGE_COSTS", "DATA_LIMITATIONS"));
    var qualities = storage.quality(batchId);
    boolean unsafe = today.isAfter(stored.getExpiresOn());
    if (qualities.isEmpty()) {
      limitations.add("QUALITY_INFORMATION_MISSING");
      facts.put("quality", Map.of("status", "MISSING"));
    } else {
      var quality = qualities.get(0);
      Map<String, Object> q = new LinkedHashMap<>();
      for (String field :
          List.of(
              "condition",
              "inspected_at",
              "remaining_shelf_days",
              "review_on",
              "temperature_centi_c",
              "observed_damaged_grams")) {
        q.put(field, quality.get(field));
      }
      facts.put("quality", q);
      if (quality.get("review_on") != null) {
        facts.put("nextReviewOn", quality.get("review_on").toString());
      }
      unsafe = unsafe || "SPOILED".equals(quality.get("condition"));
      if (((Number) quality.get("remaining_shelf_days")).intValue() <= 1
          || quality.get("review_on") != null
              && !LocalDate.parse(quality.get("review_on").toString()).isAfter(today.plusDays(1))) {
        reasonCodes.add("QUALITY_REVIEW_SOON");
      }
    }
    var product = catalog.product(request.getProductId()).getDomain();
    facts.put("productName", product.getName());
    var requirements = product.getRequirements();
    facts.put(
        "configuredProductRequirements",
        Map.of(
            "minimumCelsius",
            requirements.getMinimumCelsius().toPlainString(),
            "maximumCelsius",
            requirements.getMaximumCelsius().toPlainString(),
            "requiresAirflow",
            requirements.hasAirflow()));
    facts.put("saleProhibited", unsafe);
    if (unsafe) {
      reasonCodes.add("UNSAFE_NO_SALE");
      limitations.add("UNSAFE_OR_EXPIRED_NO_SALE");
    }
    String market = null, type = null;
    List<Map<String, Object>> forecastFacts = new ArrayList<>();
    Set<Long> horizons = new HashSet<>();
    DataProvenance selectedSource = null;
    facts.put("demoEnvironment", simulatedDemo);
    for (String forecastId : body.getForecastIds()) {
      var forecast = markets.forecast(Checks.id(forecastId));
      DataProvenance source = DataProvenance.valueOf(forecast.get("provenance").toString());
      if (selectedSource != null && source != selectedSource)
        throw new IllegalArgumentException(
            "Advisor forecasts must share the same explicit data source");
      selectedSource = source;
      facts.put(
          "provenance",
          source == DataProvenance.SIMULATED
              ? (simulatedDemo
                  ? "SIMULATED_DEMO_WITH_CALCULATED_FORECASTS"
                  : "SIMULATED_WITH_CALCULATED_FORECASTS")
              : (simulatedDemo
                  ? "REPORTED_DEMO_WITH_CALCULATED_FORECASTS"
                  : "ACTUAL_OBSERVATIONS_WITH_CALCULATED_FORECASTS"));
      if (!request.getProductId().equals(forecast.get("product_id"))) {
        throw new IllegalArgumentException("Forecast product mismatch");
      }
      if (market == null) {
        market = forecast.get("market_id").toString();
        type = forecast.get("price_type").toString();
      }
      if (!market.equals(forecast.get("market_id")) || !type.equals(forecast.get("price_type"))) {
        throw new IllegalArgumentException("Advisor scenarios must share market and price type");
      }
      LocalDate target = LocalDate.parse(forecast.get("target_on").toString());
      long horizon = ChronoUnit.DAYS.between(today, target);
      if (!Set.of(7L, 14L, 30L).contains(horizon)
          || !forecast.get("cutoff_on").equals(today.toString())
          || !horizons.add(horizon)) {
        limitations.add("UNSUPPORTED_OR_DUPLICATE_FORECAST_HORIZON");
        continue;
      }
      var projected = new MarketRequests.Projection();
      projected.setForecastId(forecastId);
      projected.setTransportBdt(body.getTransportBdt());
      projected.setHandlingBdt(body.getHandlingBdt());
      projected.setOtherCostBdt(body.getOtherCostBdt());
      projected.setMaxQualityAgeHours(body.getMaxQualityAgeHours());
      projected.setMaxMarketAgeDays(body.getMaxMarketAgeDays());
      var result = projections.project(actor, batchId, projected, financialAsOf);
      if (!result.get("status").equals("CALCULATED_UNVERIFIED_PENDING_PHASE12") || unsafe) {
        limitations.add("HORIZON_" + horizon + "_INCOMPLETE");
        if (result.get("reasons") instanceof List<?> missing) {
          for (Object reason : missing) {
            limitations.add(reason.toString());
          }
        }
        continue;
      }
      @SuppressWarnings("unchecked")
      var current = new LinkedHashMap<>((Map<String, Object>) result.get("currentSale"));
      current.put("targetOn", today.toString());
      scenarios.put("SELL_NOW", current);
      @SuppressWarnings("unchecked")
      var future = new LinkedHashMap<>((Map<String, Object>) result.get("futureSale"));
      future.put("targetOn", target.toString());
      scenarios.put("HOLD_" + horizon, future);
      facts.put("observedPriceBdtPerKg", result.get("currentObservedPriceBdtPerKg"));
      facts.put("observationDate", result.get("observedOn"));
      facts.put("existingAccruedStorageBdt", result.get("existingAccruedStorageBdt"));
      forecastFacts.add(
          Map.of(
              "horizonDays",
              horizon,
              "targetOn",
              target.toString(),
              "cutoffOn",
              forecast.get("cutoff_on"),
              "algorithm",
              forecast.get("algorithm"),
              "predictedPriceBdtPerKg",
              result.get("forecastPriceBdtPerKg"),
              "additionalStorageBdt",
              result.get("additionalFutureStorageBdt"),
              "provenance",
              forecast.get("provenance"),
              "evaluationStatus",
              forecast.get("evaluation_status")));
      if (part != null) {
        scenarios.put(
            "PARTIAL_" + horizon,
            partial(batchId, part, body, current, future, result, target, financialAsOf));
      }
    }
    if (market != null) {
      var marketRecord = markets.market(market);
      facts.put("marketName", marketRecord.get("name"));
      facts.put("marketRegion", marketRecord.get("district"));
      var series =
          markets.series(
              request.getProductId(), market, type, selectedSource, today.minusDays(30), today);
      facts.put(
          "historicalTrends",
          new MarketAnalysis().trends(MarketApplicationService.domainRows(series)));
      List<Map<String, Object>> history = new ArrayList<>();
      for (var row : series) {
        history.add(
            Map.of(
                "date",
                row.get("observed_on"),
                "priceBdtPerKg",
                BigDecimal.valueOf(((Number) row.get("price_micro_bdt")).longValue(), 6)
                    .toPlainString()));
      }
      List<Map<String, Object>> sourceFacts = new ArrayList<>();
      for (var row : series) {
        Map<String, Object> source = new LinkedHashMap<>();
        for (String field :
            List.of("observed_on", "provenance", "origin", "verification", "demo_environment"))
          source.put(field, row.get(field));
        sourceFacts.add(source);
      }
      facts.put("marketSourceContext", sourceFacts);
      facts.put(
          "marketPolicy",
          "Generated/demo observations are not verified live prices. Administrative review does not"
              + " establish independent truth.");
      facts.put("historicalPrices", history);
      facts.put("priceType", type);
    }
    facts.put("forecasts", forecastFacts);
    facts.put("scenarios", scenarios);
    facts.put("limitations", new ArrayList<>(new LinkedHashSet<>(limitations)));
    facts.put("currency", "BDT");
    facts.put("unit", "KG");
    boolean sufficient = scenarios.containsKey("SELL_NOW") && !unsafe;
    if (sufficient) {
      BigDecimal now =
          new BigDecimal(scenarios.get("SELL_NOW").get("potentialProfitBdt").toString());
      boolean futureBetter = false;
      for (var entry : scenarios.entrySet()) {
        if (!entry.getKey().equals("NO_SALE")
            && new BigDecimal(entry.getValue().get("potentialProfitBdt").toString()).compareTo(now)
                > 0) {
          futureBetter = true;
        }
      }
      reasonCodes.add(futureBetter ? "FUTURE_OUTCOME_AVAILABLE" : "CURRENT_OUTCOME_BEST");
    }
    return new AdvisorContext(
        facts, reasonCodes, scenarios.keySet(), stored.getRemainingKg(), today, sufficient);
  }

  private Map<String, Object> partial(
      String batchId,
      BigDecimal part,
      AdvisorRequest body,
      Map<String, Object> current,
      Map<String, Object> future,
      Map<String, Object> projection,
      LocalDate target,
      Instant financialAsOf) {
    var batch = loader.batch(batchId).getBatch();
    BigDecimal held = batch.getRemainingKg().subtract(part);
    BigDecimal
        currentPrice = new BigDecimal(projection.get("currentObservedPriceBdtPerKg").toString()),
        futurePrice = new BigDecimal(projection.get("forecastPriceBdtPerKg").toString());
    BigDecimal revenue =
        Checks.roundedMoney(part.multiply(currentPrice))
            .add(Checks.roundedMoney(held.multiply(futurePrice)));
    var billing = new BillingService();
    BigDecimal extra =
        billing.calculateCharge(
            batch.getUnit(),
            batch.getRate(),
            held,
            financialAsOf,
            target.atStartOfDay(ZoneId.of("Asia/Dhaka")).toInstant());
    var profit =
        new ProfitAnalysis(
            revenue,
            batch.getRemainingInitialCost(),
            Checks.money(new BigDecimal(current.get("storageCostBdt").toString()).add(extra)),
            body.getTransportBdt(),
            Checks.money(
                body.getHandlingBdt()
                    .add(body.getOtherCostBdt())
                    .add(body.getPartialAdditionalExpenseBdt())),
            "Combined partial-now/remainder-later, explicit additional expense, no shrinkage"
                + " model");
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("targetOn", target.toString());
    out.put("sellNowKg", part.toPlainString());
    out.put("holdKg", held.toPlainString());
    out.put("revenueBdt", profit.getRevenue().toPlainString());
    out.put("initialCostBdt", profit.getInitialCost().toPlainString());
    out.put("storageCostBdt", profit.getStorageCost().toPlainString());
    out.put("transportBdt", profit.getTransportCost().toPlainString());
    out.put("handlingAndOtherBdt", profit.getOtherCost().toPlainString());
    out.put("potentialProfitBdt", profit.getNetProfit().toPlainString());
    return out;
  }
}
