package com.almamun252.stockpilotai;

import bd.edu.diu.stockpilot.service.AccountsViewService;
import bd.edu.diu.stockpilot.service.SaleReviewService;
import java.math.*;
import java.util.*;
import org.json.*;

/** Native adapter reuses the same Java review/ledger calculations as the web application. */
final class NativeExperience {
  private final LocalStore store;
  private final OwnedOperations owned;
  private final NativeReports reports;

  NativeExperience(LocalStore store) {
    this.store = store;
    owned = new OwnedOperations(store, new DomainBridge(store));
    reports = new NativeReports(store);
  }

  JSONArray comparisons(Access actor, JSONObject query) throws Exception {
    String product = Json.text(query, "productId"),
        type = query.optString("priceType", "WHOLESALE");
    if (!Set.of("WHOLESALE", "RETAIL").contains(type))
      throw new NativeFailure(400, "Unsupported price type");
    JSONArray result = new JSONArray();
    var prices =
        new MarketOperations(
            store,
            new DomainBridge(store),
            owned,
            new WarehouseOperations(store, new DomainBridge(store)));
    for (var location : store.all("markets")) {
      if (!location.optBoolean("active", true)) continue;
      String market = location.getString("id"), source = "ACTUAL";
      var series =
          prices.observations(
              product,
              market,
              type,
              source,
              LocalStore.today().minusDays(365).toString(),
              LocalStore.today().toString());
      if (series.isEmpty()) {
        source = "SIMULATED";
        series =
            prices.observations(
                product,
                market,
                type,
                source,
                LocalStore.today().minusDays(365).toString(),
                LocalStore.today().toString());
      }
      if (!series.isEmpty()) {
        var row = series.get(series.size() - 1);
        result.put(
            Json.obj(
                "marketId",
                market,
                "observedOn",
                row.getString("observed_on"),
                "priceBdtPerKg",
                row.getString("priceBdtPerKg"),
                "provenance",
                source));
      }
    }
    return result;
  }

  JSONObject registrationCosts(JSONObject body) throws Exception {
    var input = new java.util.LinkedHashMap<String,Object>();
    for (String key : java.util.List.of("quantityKg","acquisitionBdt","priceBdtPerKg","transportBdt","handlingBdt")) {
      if (!body.isNull(key)) input.put(key,body.get(key));
    }
    return new JSONObject(bd.edu.diu.stockpilot.service.RegistrationCosts.preview(input));
  }

  JSONObject cost(JSONObject body) throws Exception {
    return new JSONObject(
        new SaleReviewService()
            .cost(Json.quantity(body, "quantityKg"), Json.decimal(body, "priceBdtPerKg")));
  }

  JSONObject review(Access actor, JSONObject body) throws Exception {
    String id = Json.text(body, "id");
    JSONObject row = actor.own(id);
    boolean released = body.optString("context").equals("RELEASE"), complete;
    BigDecimal quantity, cost, storage = BigDecimal.ZERO;
    if (released) {
      if (!store.kind(id).equals("releases")) throw new NativeFailure(400, "Choose released stock");
      quantity = BigDecimal.valueOf(row.getLong("quantity_grams"), 3);
      cost = Json.paisa(row, "initial_cost_paisa");
      storage = Json.paisa(row, "storage_cost_paisa");
      complete = true;
      for (var sale : store.all("sales"))
        if (id.equals(sale.optString("releaseId", sale.optString("release_id")))) {
          quantity = quantity.subtract(BigDecimal.valueOf(sale.getLong("quantity_grams"), 3));
          cost = cost.subtract(Json.paisa(sale, "initial_cost_paisa"));
          storage = storage.subtract(Json.paisa(sale, "storage_cost_paisa"));
        }
      for (var item : store.all("invoice-items"))
        if (actor.canRead(item.getString("id")) && item.optString("kind").equals("HANDLING"))
          complete = false;
    } else {
      if (!body.optString("context").equals("OWNED") || !store.kind(id).equals("owned"))
        throw new NativeFailure(400, "Choose owned stock");
      if (!row.isNull("unit_id")) actor.ownerWarehouse(row.getString("warehouse_id"));
      for (var condition : owned.history(id, "conditions")) {
        if (Set.of("SPOILAGE", "UNUSUAL_SMELL", "PESTS").contains(condition.optString("condition")))
          throw new NativeFailure(
              409, "Reported condition prevents sale; update the physical assessment");
        break;
      }
      quantity = Json.kg(row);
      cost = Json.paisa(row, "remaining_cost_paisa");
      complete = row.optInt("costs_complete") == 1;
    }
    return new JSONObject(
        new SaleReviewService()
            .review(
                quantity,
                cost,
                storage,
                complete,
                Json.quantity(body, "quantityKg"),
                Json.decimal(body, "priceBdtPerKg"),
                Json.money(body, "transportBdt"),
                Json.money(body, "handlingBdt"),
                Json.money(body, "otherBdt"),
                released));
  }

  JSONObject accounts(Access actor, JSONObject query) throws Exception {
    actor.eligible();
    List<Map<String, Object>> stocks = new ArrayList<>(),
        sales = new ArrayList<>(),
        invoices = new ArrayList<>();
    for (var row : store.all("owned"))
      if (actor.canRead(row.getString("id")))
        stocks.add(Json.map(owned.detail(actor, row.getString("id"))));
    if (Set.of("FARMER", "TRADER").contains(actor.role)) {
      for (var row : store.all("sales"))
        if (actor.canRead(row.getString("id"))) {
          row = reports.enrich(row);
          var release = store.get(row.optString("releaseId", row.optString("release_id")));
          var batch = store.get(release.optString("batchId", release.optString("batch_id")));
          row.put("productId", batch.getString("productId"));
          BigDecimal income = Json.paisa(row, "revenue_paisa"),
              cost =
                  Json.sum(
                      Json.paisa(row, "initial_cost_paisa"),
                      Json.paisa(row, "storage_cost_paisa"),
                      Json.paisa(row, "transport_paisa"),
                      Json.paisa(row, "other_cost_paisa"));
          boolean complete = true;
          for (var item : store.all("invoice-items"))
            if (actor.canRead(item.getString("id")) && item.optString("kind").equals("HANDLING"))
              complete = false;
          row.put("profitBdt", complete ? Json.string(income.subtract(cost)) : JSONObject.NULL);
          sales.add(Json.map(row));
        }
      for (var row : store.all("invoices"))
        if (actor.canRead(row.getString("id"))) invoices.add(Json.map(reports.enrich(row)));
    }
    JSONObject view =
        new JSONObject(
            new AccountsViewService()
                .summarize(
                    stocks,
                    sales,
                    invoices,
                    Json.nullable(query, "from"),
                    Json.nullable(query, "to")));
    BigDecimal quantity = BigDecimal.ZERO;
    for (String kind : List.of("owned", "batches"))
      for (var row : store.all(kind))
        if (actor.canRead(row.getString("id"))
            && (kind.equals("owned") || actor.id.equals(row.optString("ownerId"))))
          quantity = quantity.add(Json.kg(row));
    view.put("storedQuantityKg", quantity.toPlainString());
    return view;
  }

  JSONObject market(Access actor, JSONObject query) throws Exception {
    String market = Json.text(query, "marketId"),
        type = query.optString("priceType", "WHOLESALE"),
        provenance = query.optString("provenance", "AUTO");
    if (!store.kind(market).equals("markets") || !Set.of("WHOLESALE", "RETAIL").contains(type))
      throw new NativeFailure(400, "Choose a market and price type");
    if (!Set.of("AUTO", "ACTUAL", "SIMULATED").contains(provenance))
      throw new NativeFailure(400, "Invalid price source");
    DomainBridge domain = new DomainBridge(store);
    MarketOperations prices =
        new MarketOperations(store, domain, owned, new WarehouseOperations(store, domain));
    JSONArray items = new JSONArray();
    String latest = "";
    for (var product : store.all("products")) {
      if (!product.optBoolean("active", true)) continue;
      String chosen = provenance.equals("AUTO") ? "ACTUAL" : provenance;
      var series =
          prices.observations(
              product.getString("id"),
              market,
              type,
              chosen,
              LocalStore.today().minusDays(365).toString(),
              LocalStore.today().toString());
      if (provenance.equals("AUTO") && series.isEmpty()) {
        chosen = "SIMULATED";
        series =
            prices.observations(
                product.getString("id"),
                market,
                type,
                chosen,
                LocalStore.today().minusDays(365).toString(),
                LocalStore.today().toString());
      }
      if (series.isEmpty()) continue;
      var observation = series.get(series.size() - 1);
      String date = observation.getString("observed_on");
      if (date.compareTo(latest) > 0) latest = date;
      JSONObject item =
          Json.obj(
              "productId",
              product.getString("id"),
              "productName",
              product.getString("name"),
              "priceBdtPerKg",
              observation.getString("priceBdtPerKg"),
              "observedOn",
              date,
              "verification",
              observation.optString("verification", "UNREVIEWED"),
              "demo_environment",
              observation.optInt("demo_environment", 0),
              "source",
              observation.optString("source"),
              "provenance",
              chosen,
              "trend",
              new bd.edu.diu.stockpilot.analysis.market.MarketAnalysis()
                  .trends(prices.domainRows(series))
                  .get("trend"));
      List<Map<String, Object>> movementRows = new ArrayList<>();
      for (var row : series) movementRows.add(Json.map(row));
      for (var field :
          bd.edu.diu.stockpilot.service.market.MarketPriceSelection.movement(movementRows)
              .entrySet())
        item.put(field.getKey(), field.getValue() == null ? JSONObject.NULL : field.getValue());
      items.put(item);
    }
    return Json.obj(
        "items",
        items,
        "latestObservationDate",
        latest,
        "marketId",
        market,
        "priceType",
        type,
        "provenance",
        provenance);
  }
}
