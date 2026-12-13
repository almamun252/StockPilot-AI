package com.almamun252.stockpilotai;

import bd.edu.diu.stockpilot.advisor.*;
import bd.edu.diu.stockpilot.analysis.market.*;
import bd.edu.diu.stockpilot.domain.enums.DataProvenance;
import bd.edu.diu.stockpilot.domain.market.*;
import bd.edu.diu.stockpilot.domain.owned.OwnedStock;
import bd.edu.diu.stockpilot.domain.port.PriceForecastingStrategy;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.*;
import java.time.*;
import java.util.*;
import org.json.*;

final class MarketOperations {
  final LocalStore store;
  final DomainBridge domain;
  final OwnedOperations owned;
  final WarehouseOperations warehouse;

  MarketOperations(
      LocalStore store, DomainBridge domain, OwnedOperations owned, WarehouseOperations warehouse) {
    this.store = store;
    this.domain = domain;
    this.owned = owned;
    this.warehouse = warehouse;
  }

  List<JSONObject> observations(
      String product, String market, String type, String provenance, String from, String to)
      throws Exception {
    return store.marketSeries(product, market, type, provenance, from, to);
  }

  List<MarketPriceRecord> domainRows(List<JSONObject> rows) throws Exception {
    List<MarketPriceRecord> result = new ArrayList<>();
    for (var row : rows)
      result.add(
          new MarketPriceRecord(
              row.optString("product_id", row.optString("productId")),
              row.optString("market_id", row.optString("marketId")),
              LocalDate.parse(row.optString("observed_on", row.optString("observedOn"))),
              new BigDecimal(row.getString("priceBdtPerKg")),
              DataProvenance.valueOf(row.getString("provenance"))));
    return result;
  }

  JSONObject analysis(JSONObject query) throws Exception {
    var rows =
        observations(
            query.optString("productId"),
            query.optString("marketId"),
            query.optString("priceType", "WHOLESALE"),
            query.optString("provenance", "SIMULATED"),
            query.optString("from", null),
            query.optString("to", null));
    return Json.obj(
        "series",
        Json.array(rows),
        "analysis",
        new JSONObject(new MarketAnalysis().trends(domainRows(rows))),
        "provenance",
        query.optString("provenance", "SIMULATED"),
        "currency",
        "BDT",
        "unit",
        "KG");
  }

  JSONObject forecast(Access actor, JSONObject body) throws Exception {
    String product = Json.text(body, "productId"), market = Json.text(body, "marketId");
    if (!store.kind(product).equals("products") || !store.kind(market).equals("markets"))
      throw new NativeFailure(400, "Choose an available product and market");
    String provenance = body.optString("provenance", "SIMULATED");
    DataProvenance.valueOf(provenance);
    int horizon = body.optInt("horizonDays", 7), days = body.optInt("windowDays", 30);
    LocalDate cutoff = LocalDate.parse(body.optString("cutoff", LocalStore.today().toString()));
    if (cutoff.isAfter(LocalStore.today()))
      throw new NativeFailure(400, "Forecast cutoff cannot be future");
    var input =
        observations(
            product,
            market,
            body.optString("priceType", "WHOLESALE"),
            provenance,
            cutoff.minusDays(days - 1).toString(),
            cutoff.toString());
    var window = new ForecastWindow(days, new BigDecimal(body.optString("maximumRatio", "4")));
    String algorithm = body.optString("algorithm", "LINEAR_REGRESSION");
    PriceForecastingStrategy strategy =
        switch (algorithm) {
          case "SIMPLE_MOVING_AVERAGE" -> new SimpleMovingAverage(window);
          case "WEIGHTED_MOVING_AVERAGE" -> new WeightedMovingAverage(window);
          case "LINEAR_REGRESSION" -> new LinearRegression(window);
          default -> throw new NativeFailure(400, "Unsupported algorithm");
        };
    if (input.isEmpty()
        || !input.get(input.size() - 1).optString("observed_on").equals(cutoff.toString()))
      return Json.obj(
          "status",
          "INSUFFICIENT_DATA",
          "reason",
          "No observation at requested cutoff; record data or choose its date");
    try {
      var value = strategy.forecast(domainRows(input), cutoff.plusDays(horizon));
      return store.save(
          "forecasts",
          Json.obj(
              "id",
              LocalStore.id(),
              "product_id",
              product,
              "productId",
              product,
              "market_id",
              market,
              "marketId",
              market,
              "price_type",
              body.optString("priceType", "WHOLESALE"),
              "provenance",
              provenance,
              "algorithm",
              algorithm,
              "cutoff_on",
              cutoff.toString(),
              "target_on",
              value.getTargetDate().toString(),
              "horizon_days",
              horizon,
              "window_days",
              days,
              "predictedPriceBdtPerKg",
              value.getPredictedPrice().toPlainString(),
              "generated_at",
              LocalStore.now(),
              "evaluation_status",
              "NOT_EVALUATED",
              "kind",
              "CALCULATED_FORECAST",
              "sourcePolicy",
              "Generated and reported sources are selected separately; reviewed demo samples remain"
                  + " demo data",
              "inputSources",
              Json.array(input)),
          null,
          null,
          null);
    } catch (bd.edu.diu.stockpilot.domain.exception.InsufficientMarketDataException e) {
      return Json.obj("status", "INSUFFICIENT_DATA", "reason", e.getMessage());
    }
  }

  JSONObject evaluate(JSONObject body) throws Exception {
    String algorithm = body.optString("algorithm", "LINEAR_REGRESSION");
    var window =
        new ForecastWindow(
            body.optInt("windowDays", 30), new BigDecimal(body.optString("maximumRatio", "4")));
    PriceForecastingStrategy strategy =
        switch (algorithm) {
          case "SIMPLE_MOVING_AVERAGE" -> new SimpleMovingAverage(window);
          case "WEIGHTED_MOVING_AVERAGE" -> new WeightedMovingAverage(window);
          default -> new LinearRegression(window);
        };
    return new JSONObject(
        new MarketAnalysis()
            .evaluate(
                domainRows(
                    observations(
                        body.getString("productId"),
                        body.getString("marketId"),
                        body.optString("priceType", "WHOLESALE"),
                        body.optString("provenance", "SIMULATED"),
                        null,
                        body.optString("cutoff", LocalStore.today().toString()))),
                strategy,
                body.optInt("horizonDays", 7)));
  }

  JSONObject projection(Access actor, String stock, JSONObject body, boolean personal)
      throws Exception {
    JSONObject row = actor.own(stock);
    String product = personal ? row.getString("product_id") : row.getString("productId");
    BigDecimal remaining = Json.kg(row),
        quantity = body.has("quantityKg") ? Json.quantity(body, "quantityKg") : remaining;
    new OwnedStock(remaining, BigDecimal.ZERO).allocatedCost(quantity);
    JSONObject saved;
    String market;
    if (body.has("forecastId")) {
      saved = store.get(body.getString("forecastId"));
      if (!product.equals(saved.optString("product_id")))
        throw new NativeFailure(400, "Forecast product mismatch");
      market = saved.getString("market_id");
    } else {
      market = Json.text(body, "marketId");
      saved =
          forecast(
              actor,
              Json.obj(
                  "productId",
                  product,
                  "marketId",
                  market,
                  "priceType",
                  "WHOLESALE",
                  "provenance",
                  "SIMULATED",
                  "cutoff",
                  LocalStore.today().toString(),
                  "windowDays",
                  30,
                  "horizonDays",
                  body.optInt("horizonDays", 7),
                  "algorithm",
                  "LINEAR_REGRESSION"));
    }
    var prices =
        observations(
            product,
            market,
            "WHOLESALE",
            saved.optString("provenance", "SIMULATED"),
            null,
            LocalStore.today().toString());
    JSONObject latest = prices.isEmpty() ? null : prices.get(prices.size() - 1);
    BigDecimal
        currentPrice = latest == null ? null : new BigDecimal(latest.getString("priceBdtPerKg")),
        futurePrice = Json.decimal(saved, "predictedPriceBdtPerKg");
    BigDecimal costPool =
        personal
            ? Json.paisa(row, "remaining_cost_paisa")
            : new BigDecimal(row.getString("remainingCostBdt"))
                .add(new BigDecimal(row.optString("remainingStorageBdt", "0.00")))
                .add(domain.accrued(row));
    BigDecimal allocated = new OwnedStock(remaining, costPool).allocatedCost(quantity);
    BigDecimal transport = Json.money(body, "transportBdt"),
        handling = Json.money(body, "handlingBdt"),
        other = Json.money(body, body.has("otherBdt") ? "otherBdt" : "otherCostBdt");
    BigDecimal fees =
        transport == null || handling == null || other == null
            ? null
            : transport.add(handling).add(other);
    int horizon = saved.optInt("horizon_days", 7);
    BigDecimal additional = Json.money(body, "additionalStorageBdt");
    if (additional == null) {
      if (personal && !row.isNull("location_id")) {
        JSONObject location = store.get(row.getString("location_id"));
        BigDecimal daily = Json.decimal(location, "dailyExpenseBdt");
        BigDecimal occupied = BigDecimal.ZERO;
        for (var value : store.all("owned"))
          if (row.getString("location_id").equals(value.optString("location_id")))
            occupied = occupied.add(Json.kg(value));
        if (daily != null && occupied.signum() > 0)
          additional =
              Checks.roundedMoney(
                  daily
                      .multiply(BigDecimal.valueOf(horizon))
                      .multiply(quantity)
                      .divide(occupied, 8, RoundingMode.HALF_UP));
      } else if (!personal)
        additional =
            domain.charge(
                row,
                quantity,
                Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS),
                Instant.now()
                    .truncatedTo(java.time.temporal.ChronoUnit.SECONDS)
                    .plusSeconds(horizon * 86400L));
    }
    boolean complete = fees != null && (!personal || row.optInt("costs_complete") == 1);
    BigDecimal
        revenue =
            currentPrice == null ? null : Checks.roundedMoney(currentPrice.multiply(quantity)),
        futureRevenue =
            futurePrice == null ? null : Checks.roundedMoney(futurePrice.multiply(quantity));
    BigDecimal
        nowProfit =
            !complete || revenue == null ? null : revenue.subtract(allocated).subtract(fees),
        laterProfit =
            !complete || futureRevenue == null || additional == null
                ? null
                : futureRevenue.subtract(allocated).subtract(fees).subtract(additional);
    boolean conditionKnown;
    if (personal) {
      var history = owned.history(stock, "conditions");
      conditionKnown =
          !history.isEmpty()
              && history.get(0).optString("condition").equals("NORMAL")
              && !Instant.parse(history.get(0).getString("observed_at"))
                  .isBefore(Instant.now().minusSeconds(86400));
    } else conditionKnown = !warehouse.saleBlocked(row);
    boolean fresh =
        latest != null
            && !LocalDate.parse(latest.getString("observed_on"))
                .isBefore(LocalStore.today().minusDays(1));
    String action =
        !conditionKnown
            ? "CHECK_CONDITION"
            : nowProfit == null || laterProfit == null || !fresh
                ? "INSUFFICIENT_DATA"
                : laterProfit.compareTo(nowProfit) > 0 ? "HOLD" : "SELL_NOW";
    JSONObject result =
        Json.obj(
            "id",
            LocalStore.id(),
            "stockId",
            stock,
            "kind",
            "PROJECTION_NOT_A_SALE",
            "action",
            action,
            "quantityKg",
            Json.string(quantity),
            "currentPriceBdtPerKg",
            Json.string(currentPrice),
            "currentObservedPriceBdtPerKg",
            Json.string(currentPrice),
            "observationDate",
            latest == null ? null : latest.optString("observed_on"),
            "forecastPriceBdtPerKg",
            Json.string(futurePrice),
            "targetOn",
            saved.optString("target_on"),
            "sellNowRevenueBdt",
            Json.string(revenue),
            "sellNowProfitBdt",
            Json.string(nowProfit),
            "sellLaterRevenueBdt",
            Json.string(futureRevenue),
            "sellLaterProfitBdt",
            Json.string(laterProfit),
            "additionalStorageBdt",
            Json.string(additional),
            "provenance",
            saved.optString("provenance", "SIMULATED"),
            "algorithm",
            saved.optString("algorithm", "LINEAR_REGRESSION"),
            "forecastId",
            saved.opt("id"),
            "status",
            complete && futurePrice != null
                ? "CALCULATED_UNVERIFIED_PENDING_PHASE12"
                : "INSUFFICIENT_DATA",
            "reasons",
            Json.array(
                List.of(
                    conditionKnown
                        ? "Uses the recorded condition; not a food-safety certificate."
                        : "Check product condition first.",
                    complete ? "Uses explicit recorded costs." : "Applicable costs are incomplete.",
                    "Forecast prices and future expenses are uncertain.")),
            "currentSale",
            Json.obj(
                "revenueBdt", Json.string(revenue), "potentialProfitBdt", Json.string(nowProfit)),
            "futureSale",
            Json.obj(
                "revenueBdt",
                Json.string(futureRevenue),
                "potentialProfitBdt",
                Json.string(laterProfit)),
            "createdAt",
            LocalStore.now());
    result.put("projectionId", result.getString("id"));
    result.put(
        "marketSourceContext",
        Json.obj(
            "productName",
            store.get(product).optString("name"),
            "marketName",
            store.get(market).optString("name"),
            "productId",
            product,
            "marketId",
            market,
            "priceType",
            "WHOLESALE",
            "provenance",
            saved.optString("provenance", "SIMULATED"),
            "verification",
            latest == null ? "UNAVAILABLE" : latest.optString("verification", "UNREVIEWED"),
            "demoEnvironment",
            true,
            "observedOn",
            latest == null ? null : latest.optString("observed_on"),
            "source",
            latest == null ? null : latest.optString("source"),
            "forecastCutoff",
            saved.optString("cutoff_on"),
            "forecastAlgorithm",
            saved.optString("algorithm")));
    return store.save("projections", result, actor.id, null, stock);
  }

  JSONObject recommend(Access actor, String batch, JSONObject body) throws Exception {
    JSONArray ids = body.optJSONArray("forecastIds");
    JSONObject request = new JSONObject(body.toString());
    if (ids != null && ids.length() > 0) request.put("forecastId", ids.getString(0));
    else
      return Json.obj(
          "id",
          LocalStore.id(),
          "action",
          "INSUFFICIENT_DATA",
          "origin",
          "INSUFFICIENT_DATA",
          "explanation",
          "Choose a Java forecast and provide known expenses.",
          "financialScenarios",
          new JSONObject());
    JSONObject projection = projection(actor, batch, request, false);
    String action = projection.getString("action");
    if (action.equals("CHECK_CONDITION")) action = "INSUFFICIENT_DATA";
    String explanation =
        body.optString("language").equals("bn")
            ? "জাভার স্থানীয় হিসাব। বাজারদর ও খরচের অনিশ্চয়তা যাচাই করুন।"
            : "Local Java comparison; review condition, costs and forecast uncertainty. No sale is"
                + " executed.";
    JSONObject result =
        Json.obj(
            "id",
            LocalStore.id(),
            "batchId",
            batch,
            "action",
            action,
            "origin",
            "LOCAL_RULE_BASED",
            "provider_status",
            "OFFLINE_LOCAL_RULES",
            "explanation",
            explanation,
            "isCurrent",
            true,
            "financialScenarios",
            Json.obj(
                "SELL_NOW", projection.get("currentSale"), "HOLD_7", projection.get("futureSale")),
            "generatedAt",
            LocalStore.now());
    return store.save("recommendations", result, actor.id, null, batch);
  }

  JSONObject marketCompare(Access actor, String stock, JSONObject body) throws Exception {
    JSONObject row = actor.own(stock);
    BigDecimal quantity = Json.quantity(body, "quantityKg");
    new OwnedStock(Json.kg(row), BigDecimal.ZERO).allocatedCost(quantity);
    JSONArray choices = body.getJSONArray("markets");
    if (choices.length() < 2 || choices.length() > 5)
      throw new NativeFailure(400, "Compare two to five markets");
    JSONArray output = new JSONArray();
    BigDecimal best = null;
    String winner = null;
    boolean comparable = true;
    Set<String> unique = new HashSet<>();
    for (int i = 0; i < choices.length(); i++) {
      var choice = choices.getJSONObject(i);
      String market = Json.text(choice, "marketId");
      if (!unique.add(market)) throw new NativeFailure(400, "Choose distinct markets");
      var observations =
          observations(
              row.getString("product_id"),
              market,
              "WHOLESALE",
              "SIMULATED",
              null,
              LocalStore.today().toString());
      var latest = observations.isEmpty() ? null : observations.get(observations.size() - 1);
      BigDecimal transport = Json.money(choice, "transportBdt"),
          handling = Json.money(choice, "handlingBdt"),
          other = Json.money(choice, "otherBdt");
      BigDecimal price = latest == null ? null : new BigDecimal(latest.getString("priceBdtPerKg")),
          net =
              price == null || transport == null || handling == null || other == null
                  ? null
                  : Checks.roundedMoney(price.multiply(quantity))
                      .subtract(transport)
                      .subtract(handling)
                      .subtract(other);
      if (net == null || !latest.optString("observed_on").equals(LocalStore.today().toString()))
        comparable = false;
      if (net != null && (best == null || net.compareTo(best) > 0)) {
        best = net;
        winner = market;
      }
      output.put(
          Json.obj(
              "marketId",
              market,
              "marketName",
              store.get(market).getString("name"),
              "priceBdtPerKg",
              Json.string(price),
              "observedOn",
              latest == null ? null : latest.optString("observed_on"),
              "netProceedsBdt",
              Json.string(net),
              "provenance",
              "SIMULATED"));
    }
    JSONObject result =
        Json.obj(
            "id",
            LocalStore.id(),
            "stockId",
            stock,
            "markets",
            output,
            "comparable",
            comparable,
            "bestMarketId",
            comparable ? winner : null,
            "createdAt",
            LocalStore.now());
    result.put("projectionId", result.getString("id"));
    return store.save("projections", result, actor.id, null, stock);
  }

  JSONObject storageCompare(Access actor, JSONObject body) throws Exception {
    actor.eligible();
    JSONObject location = actor.own(body.getString("locationId")),
        unit = store.get(body.getString("unitId")),
        product = store.get(body.getString("productId"));
    BigDecimal quantity = Json.quantity(body, "quantityKg");
    int days = Integer.parseInt(body.getString("days"));
    if (days < 1 || days > 365) throw new NativeFailure(400, "Compare 1–365 days");
    BigDecimal daily = Json.decimal(location, "dailyExpenseBdt"),
        personalTransport = Json.money(body, "personalTransportBdt"),
        warehouseTransport = Json.money(body, "warehouseTransportBdt");
    JSONObject fake =
        Json.obj(
            "rateId",
            domain.latestRate(unit.getString("id")).getString("id"),
            "unitId",
            unit.getString("id"));
    BigDecimal warehouseCost =
        warehouseTransport == null
            ? null
            : domain
                .charge(
                    fake,
                    quantity,
                    Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS),
                    Instant.now()
                        .truncatedTo(java.time.temporal.ChronoUnit.SECONDS)
                        .plusSeconds(days * 86400L))
                .add(warehouseTransport);
    JSONObject result =
        Json.obj(
            "id",
            LocalStore.id(),
            "personalEstimateBdt",
            daily == null || personalTransport == null
                ? null
                : Json.string(daily.multiply(BigDecimal.valueOf(days)).add(personalTransport)),
            "warehouseStorageAndTransportEstimateBdt",
            Json.string(warehouseCost),
            "warehouseCapacityAvailable",
            domain
                    .occupied(unit.getString("id"))
                    .add(quantity)
                    .compareTo(domain.unit(unit).getCapacityKg())
                <= 0,
            "warehouseCompatible",
            domain.unit(unit).isCompatible(domain.product(product)),
            "personalEnvironment",
            location.optString("environment"),
            "limitations",
            Json.array(
                List.of(
                    "Personal expense assumes exclusive use; shared allocation is unknown.",
                    "Rates exclude unquoted handling charges. Storage does not guarantee food"
                        + " safety.")));
    result.put("projectionId", result.getString("id"));
    return store.save("projections", result, actor.id, null, null);
  }
}
