package com.almamun252.stockpilotai;

import java.math.*;
import java.util.*;
import org.json.*;

final class NativeReports {
  final LocalStore store;
  final DomainBridge domain;
  final OwnedOperations owned;

  NativeReports(LocalStore store) {
    this.store = store;
    domain = new DomainBridge(store);
    owned = new OwnedOperations(store, domain);
  }

  JSONObject enrich(JSONObject row) throws Exception {
    String kind = store.kind(row.getString("id"));
    if (kind.equals("owned")) return owned.decorate(row);
    if (kind.equals("warehouses")) {
      BigDecimal capacity = BigDecimal.ZERO;
      BigDecimal occupied = BigDecimal.ZERO;
      for (var unit : store.all("storage-units")) {
        String unitWarehouse = unit.optString("warehouseId", unit.optString("warehouse_id"));
        if (!row.getString("id").equals(unitWarehouse)) continue;
        // Reuse the domain occupancy calculation for customer batches and owner stock.
        capacity = capacity.add(Json.decimal(unit, "capacityKg"));
        occupied = occupied.add(domain.occupied(unit.getString("id")));
      }
      row.put("capacityKg", Json.string(capacity))
          .put("occupiedCapacityKg", Json.string(occupied))
          .put("availableCapacityKg", Json.string(capacity.subtract(occupied)));
    }
    if (kind.equals("storage-units")) {
      BigDecimal used = domain.occupied(row.getString("id"));
      row.put("occupiedKg", Json.string(used))
          .put("occupiedCapacityKg", Json.string(used))
          .put(
              "availableKg",
              Json.string(new BigDecimal(row.getString("capacityKg")).subtract(used)))
          .put("availableCapacityKg", row.get("availableKg"));
    }
    if (kind.equals("invoices")) {
      JSONArray items = new JSONArray(), payments = new JSONArray();
      BigDecimal amount = BigDecimal.ZERO, paid = BigDecimal.ZERO;
      for (var item : store.all("invoice-items"))
        if (row.getString("id").equals(item.optString("invoiceId", item.optString("invoice_id")))) {
          items.put(item);
          amount = amount.add(new BigDecimal(item.getString("amountBdt")));
        }
      for (var payment : store.all("payments"))
        if (row.getString("id")
            .equals(payment.optString("invoiceId", payment.optString("invoice_id")))) {
          payments.put(payment);
          paid = paid.add(new BigDecimal(payment.getString("amountBdt")));
        }
      row.put("items", items)
          .put("payments", payments)
          .put("totalBdt", Json.string(amount))
          .put("paidBdt", Json.string(paid))
          .put("outstandingBdt", Json.string(amount.subtract(paid)))
          .put(
              "paymentState",
              paid.compareTo(amount) >= 0 ? "PAID" : paid.signum() > 0 ? "PARTIAL" : "UNPAID");
    }
    if (kind.equals("releases")
        || kind.equals("sales")
        || kind.equals("owned-movements")
        || kind.equals("personal-sales"))
      if (!row.has("quantityKg") && row.has("quantity_grams"))
        row.put("quantityKg", BigDecimal.valueOf(row.optLong("quantity_grams"), 3).toPlainString());
    if (kind.equals("releases")) {
      BigDecimal eligible = new BigDecimal(row.getString("quantityKg"));
      for (var sale : store.all("sales"))
        if (row.getString("id").equals(sale.optString("releaseId", sale.optString("release_id"))))
          eligible = eligible.subtract(BigDecimal.valueOf(sale.optLong("quantity_grams"), 3));
      row.put("eligibleQuantityKg", Json.string(eligible));
    }
    if (kind.equals("quality")) {
      if (!row.has("temperatureCelsius"))
        row.put(
            "temperatureCelsius",
            BigDecimal.valueOf(row.optLong("temperature_centi_c"), 2).toPlainString());
    }
    return row;
  }

  List<JSONObject> visible(Access actor, String kind, JSONObject query) throws Exception {
    List<JSONObject> result = new ArrayList<>();
    if (kind.equals("observations")) {
      String product = Json.text(query, "productId"), market = Json.text(query, "marketId");
      var series =
          store.marketSeries(
              product,
              market,
              query.optString("priceType", "WHOLESALE"),
              query.optString("provenance", "SIMULATED"),
              query.optString("from", "0000-01-01"),
              query.optString("to", "9999-12-31"));
      java.util.Collections.reverse(series);
      int page = query.optInt("page", 0), size = query.optInt("size", 20);
      if (page < 0 || size < 1 || size > 100) throw new NativeFailure(400, "Invalid page");
      int start = (int) Math.min(series.size(), (long) page * size);
      return new ArrayList<>(series.subList(start, Math.min(series.size(), start + size)));
    }
    for (var raw : store.all(kind)) {
      if (!actor.canRead(raw.getString("id"))) continue;
      JSONObject row = enrich(raw);
      boolean include = true;
      for (String key :
          List.of(
              "status",
              "productId",
              "warehouseId",
              "marketId",
              "priceType",
              "provenance",
              "batchId",
              "ownerId",
              "categoryId",
              "active")) {
        String expected = query.optString(key, "");
        if (expected.isEmpty()) continue;
        String alternate = key.replaceAll("([a-z])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
        String value = row.optString(key, row.optString(alternate));
        if (!expected.equals(value)) include = false;
      }
      String search = query.optString("q", "").toLowerCase(Locale.ROOT);
      if (include
          && (search.isEmpty()
              || row.optString("name", row.optString("code"))
                  .toLowerCase(Locale.ROOT)
                  .contains(search))) result.add(row);
    }
    return result;
  }

  JSONObject financial(Access actor, String warehouse, boolean administrative) throws Exception {
    if (actor.role.equals("WAREHOUSE_STAFF")) Access.deny();
    BigDecimal issued = BigDecimal.ZERO, paid = BigDecimal.ZERO, accrued = BigDecimal.ZERO;
    for (var row : store.all("invoices"))
      if ((administrative || actor.canRead(row.getString("id")))
          && (warehouse == null
              || warehouse.equals(row.optString("warehouseId", row.optString("warehouse_id"))))) {
        row = enrich(row);
        if (row.optString("status").equals("ISSUED"))
          issued = issued.add(new BigDecimal(row.getString("totalBdt")));
        paid = paid.add(new BigDecimal(row.getString("paidBdt")));
      }
    for (var batch : store.all("batches"))
      if (!administrative
          && actor.canRead(batch.getString("id"))
          && (warehouse == null || warehouse.equals(batch.optString("warehouseId"))))
        accrued = accrued.add(domain.accrued(batch));
    return Json.obj(
        "issuedBdt",
        Json.string(issued),
        "collectedBdt",
        Json.string(paid),
        "outstandingBdt",
        Json.string(issued.subtract(paid)),
        "accruedUnbilledBdt",
        Json.string(accrued),
        "currency",
        "BDT",
        "excludesProductValueAndSales",
        true);
  }

  JSONObject productSummary(Access actor) throws Exception {
    actor.eligible();
    BigDecimal quantity = BigDecimal.ZERO,
        investment = BigDecimal.ZERO,
        revenue = BigDecimal.ZERO,
        profit = BigDecimal.ZERO;
    boolean complete = true;
    for (var row : store.all("owned"))
      if (actor.canRead(row.getString("id"))) {
        quantity = quantity.add(Json.kg(row));
        investment = investment.add(Json.paisa(row, "remaining_cost_paisa"));
        var detail = owned.detail(actor, row.getString("id"));
        revenue = revenue.add(new BigDecimal(detail.getString("salesRevenueBdt")));
        if (detail.isNull("realizedProfitBdt")) complete = false;
        else profit = profit.add(new BigDecimal(detail.getString("realizedProfitBdt")));
      }
    return Json.obj(
        "remainingQuantityKg",
        Json.string(quantity),
        "remainingInvestmentBdt",
        Json.string(investment),
        "salesRevenueBdt",
        Json.string(revenue),
        "realizedProfitBdt",
        complete ? Json.string(profit) : null,
        "basis",
        "Directly managed owned products only");
  }

  JSONObject business(Access actor, String warehouse) throws Exception {
    actor.ownerWarehouse(warehouse);
    var money = financial(actor, warehouse, false);
    BigDecimal expense = BigDecimal.ZERO;
    JSONArray expenses = new JSONArray(), units = new JSONArray();
    for (var row : store.all("warehouse-expenses"))
      if (warehouse.equals(row.optString("warehouse_id", row.optString("warehouseId")))) {
        expenses.put(row);
        expense = expense.add(new BigDecimal(row.getString("amountBdt")));
      }
    for (var row : store.all("storage-units"))
      if (warehouse.equals(row.optString("warehouseId")) && row.optBoolean("active", true)) {
        row = enrich(row);
        row.put("name", row.optString("code"));
        units.put(row);
      }
    return Json.obj(
        "warehouseId",
        warehouse,
        "invoicedStorageRevenueBdt",
        money.get("issuedBdt"),
        "receivedStoragePaymentsBdt",
        money.get("collectedBdt"),
        "outstandingReceivablesBdt",
        money.get("outstandingBdt"),
        "recordedOperatingExpensesBdt",
        Json.string(expense),
        "recordedCashOperatingResultBdt",
        Json.string(new BigDecimal(money.getString("collectedBdt")).subtract(expense)),
        "recordedConditionConcerns",
        recordedConditionConcerns(warehouse),
        "expenses",
        expenses,
        "units",
        units,
        "basis",
        "CASH_RECEIPTS_MINUS_RECORDED_PAID_OPERATING_EXPENSES",
        "expenseCompleteness",
        "NOT_CERTIFIED_COMPLETE");
  }

  private int recordedConditionConcerns(String warehouse) throws Exception {
    Map<String, String> latestCondition = new HashMap<>();
    // LocalStore returns newest records first, so retain the latest observation per batch.
    for (var inspection : store.all("quality")) {
      String batchId = inspection.optString("batchId", inspection.optString("batch_id"));
      latestCondition.putIfAbsent(batchId, inspection.optString("condition"));
    }
    int concerns = 0;
    for (var batch : store.all("batches")) {
      if (!warehouse.equals(batch.optString("warehouseId")) || Json.kg(batch).signum() <= 0) continue;
      String condition = latestCondition.get(batch.getString("id"));
      if ("AT_RISK".equals(condition) || "SPOILED".equals(condition)) concerns++;
    }
    return concerns;
  }

  JSONObject salesSummary(Access actor) throws Exception {
    if (!Set.of("FARMER", "TRADER").contains(actor.role)) Access.deny();
    BigDecimal revenue = BigDecimal.ZERO, cost = BigDecimal.ZERO;
    boolean complete = true;
    for (var sale : store.all("sales"))
      if (actor.canRead(sale.getString("id"))) {
        revenue = revenue.add(Json.paisa(sale, "revenue_paisa"));
        cost =
            cost.add(
                Json.sum(
                    Json.paisa(sale, "initial_cost_paisa"),
                    Json.paisa(sale, "storage_cost_paisa"),
                    Json.paisa(sale, "transport_paisa"),
                    Json.paisa(sale, "other_cost_paisa")));
        if (sale.has("profit_paisa") && sale.isNull("profit_paisa")) complete = false;
      }
    for (var item : store.all("invoice-items"))
      if (item.optString("kind").equals("HANDLING") && actor.canRead(item.getString("id")))
        complete = false;
    return Json.obj(
        "revenueBdt",
        Json.string(revenue),
        "realizedProfitBdt",
        complete ? Json.string(revenue.subtract(cost)) : null,
        "costCompleteness",
        complete ? "COMPLETE_RECORDED_COSTS" : "INCOMPLETE_EXPENSES",
        "currency",
        "BDT");
  }

  JSONArray lookup(Access actor, JSONObject query) throws Exception {
    String kind = query.optString("kind"),
        target =
            switch (kind) {
              case "product" -> "products";
              case "category" -> "product-categories";
              case "warehouse" -> "warehouses";
              case "unit" -> "storage-units";
              case "market" -> "markets";
              case "batch" -> "batches";
              case "request" -> "storage-requests";
              case "release" -> "releases";
              case "invoice" -> "invoices";
              case "forecast" -> "forecasts";
              case "intent" -> "sale-intents";
              case "person" -> "person";
              default -> throw new NativeFailure(400, "Unknown lookup kind");
            };
    List<JSONObject> options = new ArrayList<>();
    String text = query.optString("q", "").toLowerCase(Locale.ROOT);
    if (target.equals("person")) {
      try (var cursor = store.getReadableDatabase().rawQuery("SELECT id,data FROM users", null)) {
        while (cursor.moveToNext()) {
          JSONObject user = new JSONObject(cursor.getString(1));
          boolean allowed =
              actor.role.equals("SYSTEM_ADMIN") || actor.id.equals(cursor.getString(0));
          if (!allowed)
            for (var request : store.all("storage-requests"))
              if (cursor.getString(0).equals(request.optString("ownerId"))
                  && store.assigned(request.optString("warehouseId"), actor.id, false))
                allowed = true;
          if (allowed)
            options.add(
                Json.obj(
                    "id",
                    cursor.getString(0),
                    "label",
                    user.optString("displayName") + " · " + user.optString("role")));
        }
      }
    } else
      for (var row : store.all(target))
        if (actor.canRead(row.getString("id"))) {
          String label = row.optString("name", row.optString("code", ""));
          if (target.equals("storage-units"))
            label += " · " + store.get(row.getString("warehouseId")).optString("name");
          if (target.equals("batches")
              || target.equals("storage-requests")
              || target.equals("releases")) {
            String product = row.optString("productId", row.optString("product_id"));
            if (product.isEmpty() && row.has("batch_id"))
              product = store.get(row.getString("batch_id")).optString("productId");
            label =
                store.get(product).optString("name")
                    + " · SP-"
                    + row.getString("id").substring(30).toUpperCase(Locale.ROOT);
          }
          if (label.isEmpty()) label = target + " · SP-" + row.getString("id").substring(30);
          options.add(Json.obj("id", row.getString("id"), "label", label));
        }
    options.sort(Comparator.comparing(row -> row.optString("label")));
    List<JSONObject> filtered = new ArrayList<>();
    for (var row : options)
      if (text.isEmpty()
          || row.optString("label").toLowerCase(Locale.ROOT).contains(text)
          || row.optString("id").equals(text)) filtered.add(row);
    int page = Math.max(0, query.optInt("page")),
        size = Math.max(1, Math.min(100, query.optInt("size", 100))),
        start = Math.min(filtered.size(), page * size);
    return Json.array(filtered.subList(start, Math.min(filtered.size(), start + size)));
  }
}
