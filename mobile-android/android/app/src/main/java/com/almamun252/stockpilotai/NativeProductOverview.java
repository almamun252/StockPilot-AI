package com.almamun252.stockpilotai;

import bd.edu.diu.stockpilot.service.StockValuation;
import java.math.BigDecimal;
import java.util.*;
import org.json.*;

final class NativeProductOverview {
  private final LocalApi api;

  NativeProductOverview(LocalApi api) {
    this.api = api;
  }

  JSONObject read(Access actor, String route, JSONObject query) throws Exception {
    String[] path = route.split("/");
    if (route.equals("/v10/product-overview/summary")) {
      var total = BigDecimal.ZERO;
      for (var row : api.store.all("owned"))
        if (actor.id.equals(row.optString("owner_id"))) total = total.add(Json.kg(row));
      if (Set.of("FARMER", "TRADER").contains(actor.role)) {
        for (var row : api.store.all("batches"))
          if (actor.id.equals(row.optString("ownerId"))) total = total.add(Json.kg(row));
      }
      return Json.obj("quantityKg", total.toPlainString());
    }
    if (path.length != 5) throw new NativeFailure(404, "Product unavailable");
    String id = path[4], product;
    JSONObject result = new JSONObject();
    BigDecimal quantity, investment = null;
    if (path[3].equals("OWNED") && api.store.kind(id).equals("owned")) {
      var row = api.owned.detail(actor, id);
      product = row.getString("product_id");
      quantity = Json.kg(row);
      result.put("acquisitionBdt", Json.string(Json.paisa(row, "acquisition_paisa")));
      if (row.optInt("costs_complete") == 1 || row.optBoolean("costs_complete"))
        investment = Json.paisa(row, "remaining_cost_paisa");
      result
          .put("realizedSalesBdt", row.opt("salesRevenueBdt"))
          .put("realizedProfitBdt", row.opt("realizedProfitBdt"));
      BigDecimal paid = BigDecimal.ZERO;
      for (var expense : api.owned.history(id, "product-expenses"))
        if (expense.optBoolean("paid") || expense.optInt("paid") == 1)
          paid = paid.add(Json.paisa(expense, "amount_paisa"));
      result.put("recordedOperatingCostBdt", paid.toPlainString());
    } else if (path[3].equals("BATCH") && api.store.kind(id).equals("batches")) {
      var row = actor.require(id);
      product = row.getString("productId");
      quantity = Json.kg(row);
      var booking = api.bookings.plan(row.optString("requestId"));
      var accrued = api.domain.accrued(row);
      var remainingStorage = new BigDecimal(row.optString("remainingStorageBdt", "0"));
      result.put("storageCostBdt", remainingStorage.add(accrued).toPlainString());
      if (booking.optBoolean("costsComplete", true)) {
        result.put("acquisitionBdt", row.opt("initialCostBdt"));
        investment =
            new BigDecimal(row.getString("remainingCostBdt")).add(remainingStorage).add(accrued);
      }
    } else throw new NativeFailure(404, "Product unavailable");
    BigDecimal price = null;
    String market = query.optString("marketId");
    if (!market.isEmpty())
      for (String provenance : List.of("ACTUAL", "SIMULATED")) {
        var recent =
            api.store.marketSeries(
                product,
                market,
                "WHOLESALE",
                provenance,
                LocalStore.today().minusDays(90).toString(),
                LocalStore.today().toString());
        if (!recent.isEmpty()) {
          var latest = recent.get(recent.size() - 1);
          price = BigDecimal.valueOf(latest.getLong("price_micro_bdt"), 6);
          result
              .put("priceBdtPerKg", price.toPlainString())
              .put("priceObservedOn", latest.getString("observed_on"))
              .put("priceSource", provenance);
          break;
        }
      }
    StockValuation.estimate(quantity, price, investment)
        .forEach((key, value) -> put(result, key, value));
    return result;
  }

  private void put(JSONObject result, String key, Object value) {
    try {
      result.put(key, value == null ? JSONObject.NULL : value);
    } catch (JSONException error) {
      throw new IllegalStateException("Cannot display product valuation", error);
    }
  }
}
