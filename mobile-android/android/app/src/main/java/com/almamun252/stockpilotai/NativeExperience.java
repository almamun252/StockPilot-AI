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
        provenance = query.optString("provenance", "ACTUAL");
    if (!store.kind(market).equals("markets") || !Set.of("WHOLESALE", "RETAIL").contains(type))
      throw new NativeFailure(400, "Choose a market and price type");
    bd.edu.diu.stockpilot.domain.enums.DataProvenance.valueOf(provenance);
    DomainBridge domain = new DomainBridge(store);
    MarketOperations prices =
        new MarketOperations(store, domain, owned, new WarehouseOperations(store, domain));
    JSONArray items = new JSONArray();
    String latest = "";
    for (var product : store.all("products")) {
      if (!product.optBoolean("active", true)) continue;
      var series =
          prices.observations(
              product.getString("id"),
              market,
              type,
              provenance,
              LocalStore.today().minusDays(365).toString(),
              LocalStore.today().toString());
      if (series.isEmpty()) continue;
      var observation = series.get(series.size() - 1);
      String date = observation.getString("observed_on");
      if (date.compareTo(latest) > 0) latest = date;
      items.put(
          Json.obj(
              "productId",
              product.getString("id"),
              "productName",
              product.getString("name"),
              "priceBdtPerKg",
              observation.getString("priceBdtPerKg"),
              "observedOn",
              date,
              "source",
              observation.optString("source"),
              "provenance",
              provenance,
              "trend",
              new bd.edu.diu.stockpilot.analysis.market.MarketAnalysis()
                  .trends(prices.domainRows(series))
                  .get("trend")));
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
