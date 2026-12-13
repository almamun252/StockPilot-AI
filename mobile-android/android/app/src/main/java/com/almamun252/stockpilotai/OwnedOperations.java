package com.almamun252.stockpilotai;

import bd.edu.diu.stockpilot.domain.market.ProfitAnalysis;
import bd.edu.diu.stockpilot.domain.owned.OwnedStock;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.*;
import java.time.*;
import java.util.*;
import org.json.*;

final class OwnedOperations {
  final LocalStore store;
  final DomainBridge domain;

  OwnedOperations(LocalStore store, DomainBridge domain) {
    this.store = store;
    this.domain = domain;
  }

  private String date(JSONObject body, String key, boolean required) {
    String value = body.optString(key, "");
    if (value.isEmpty()) {
      if (required) throw new NativeFailure(400, key + " is required");
      return null;
    }
    if (LocalDate.parse(value).isAfter(LocalStore.today()))
      throw new NativeFailure(400, "Recorded date cannot be in the future");
    return value;
  }

  JSONObject location(Access actor, String target, JSONObject body) throws Exception {
    actor.eligible();
    if (target != null) actor.own(target);
    String environment = Json.text(body, "environment");
    if (!Set.of("NORMAL_ROOM", "DRY", "VENTILATED", "REFRIGERATED", "COLD", "OTHER", "UNKNOWN")
        .contains(environment)) throw new NativeFailure(400, "Unknown environment");
    BigDecimal capacity = Json.decimal(body, "capacityKg"),
        temperature = Json.decimal(body, "temperatureCelsius"),
        humidity = Json.decimal(body, "humidityPercent");
    if (capacity != null) Checks.quantity(capacity);
    if (temperature != null
            && (temperature.compareTo(new BigDecimal("-100")) < 0
                || temperature.compareTo(new BigDecimal("100")) > 0)
        || humidity != null
            && (humidity.signum() < 0 || humidity.compareTo(new BigDecimal("100")) > 0))
      throw new NativeFailure(400, "Measurement outside supported range");
    BigDecimal occupied = BigDecimal.ZERO;
    if (target != null)
      for (var stock : store.all("owned"))
        if (target.equals(stock.optString("location_id"))) occupied = occupied.add(Json.kg(stock));
    if (capacity != null && capacity.compareTo(occupied) < 0
        || !body.optBoolean("active") && occupied.signum() > 0)
      throw new NativeFailure(
          409, "Occupied location cannot be deactivated or reduced below stock");
    JSONObject row =
        Json.obj(
            "id",
            target == null ? LocalStore.id() : target,
            "owner_id",
            actor.id,
            "name",
            Json.text(body, "name"),
            "storage_type",
            Json.text(body, "storageType"),
            "environment",
            environment,
            "description",
            body.opt("description"),
            "capacityKg",
            Json.string(capacity),
            "temperatureCelsius",
            Json.string(temperature),
            "humidityPercent",
            Json.string(humidity),
            "ventilation",
            body.optString("ventilation", "UNKNOWN"),
            "dailyExpenseBdt",
            Json.string(Json.money(body, "dailyExpenseBdt")),
            "active",
            body.optBoolean("active") ? 1 : 0,
            "version",
            target == null ? 0 : store.get(target).optInt("version") + 1);
    if (target == null) store.save("locations", row, actor.id, null, null);
    else store.update(row);
    return row;
  }

  JSONObject register(Access actor, JSONObject body) throws Exception {
    actor.eligible();
    String productId = Json.text(body, "productId");
    JSONObject product = store.get(productId);
    if (!store.kind(productId).equals("products") || !product.optBoolean("active", true))
      throw new NativeFailure(400, "Active agricultural product required");
    String location = body.optString("locationId", ""), unit = body.optString("unitId", "");
    if (location.isEmpty() == unit.isEmpty())
      throw new NativeFailure(400, "Choose exactly one storage context");
    BigDecimal quantity = Json.quantity(body, "quantityKg");
    String warehouse = null;
    if (!location.isEmpty()) {
      JSONObject place = actor.own(location);
      if (!store.kind(location).equals("locations") || place.optInt("active") != 1)
        throw new NativeFailure(409, "Active personal location required");
      BigDecimal current = BigDecimal.ZERO;
      for (var stock : store.all("owned"))
        if (location.equals(stock.optString("location_id"))) current = current.add(Json.kg(stock));
      BigDecimal cap = Json.decimal(place, "capacityKg");
      if (cap != null && current.add(quantity).compareTo(cap) > 0)
        throw new NativeFailure(409, "Personal storage capacity exceeded");
    } else {
      JSONObject place = store.get(unit);
      warehouse = place.getString("warehouseId");
      actor.ownerWarehouse(warehouse);
      domain.capacity(place, product, quantity);
    }
    String origin = Json.text(body, "origin");
    if (!Set.of("OWN_HARVEST", "PURCHASED", "OTHER").contains(origin))
      throw new NativeFailure(400, "Unknown product origin");
    String stored = date(body, "storedOn", true),
        source = date(body, "originOn", !origin.equals("OTHER"));
    if (source != null && source.compareTo(stored) > 0)
      throw new NativeFailure(400, "Origin date follows storage date");
    BigDecimal acquisition = Json.money(body, "acquisitionBdt"),
        transport = Json.money(body, "transportBdt"),
        handling = Json.money(body, "handlingBdt");
    var costs = new bd.edu.diu.stockpilot.service.RegistrationCosts(acquisition,transport,handling);
    boolean complete = costs.confirmedComplete(body.optBoolean("costsComplete"));
    JSONObject row =
        Json.obj(
            "id",
            LocalStore.id(),
            "owner_id",
            actor.id,
            "product_id",
            productId,
            "product_name",
            product.getString("name"),
            "location_id",
            location.isEmpty() ? null : location,
            "unit_id",
            unit.isEmpty() ? null : unit,
            "warehouse_id",
            warehouse,
            "origin",
            origin,
            "origin_on",
            source,
            "stored_on",
            stored,
            "variety",
            body.opt("variety"),
            "packaging",
            body.opt("packaging"),
            "original_grams",
            Json.grams(quantity),
            "remaining_grams",
            Json.grams(quantity),
            "acquisition_paisa",
            acquisition == null ? null : Json.paisa(acquisition),
            "remaining_cost_paisa",
            Json.paisa(costs.totalKnown()),
            "costs_complete",
            complete ? 1 : 0,
            "version",
            0,
            "created_at",
            LocalStore.now());
    store.save("owned", row, actor.id, warehouse, location.isEmpty() ? unit : location);
    movement(actor, row, "REGISTER", quantity);
    condition(
        actor, row.getString("id"), Json.obj("condition", body.optString("condition", "UNKNOWN")));
    if (transport != null) recordExpense(actor,row.getString("id"),"TRANSPORT",transport,true,stored,"Registration expense; included once in investment");
    if (handling != null) recordExpense(actor,row.getString("id"),"HANDLING",handling,true,stored,"Registration expense; included once in investment");
    return detail(actor, row.getString("id"));
  }

  void movement(Access actor, JSONObject row, String kind, BigDecimal quantity) throws Exception {
    store.save(
        "owned-movements",
        Json.obj(
            "stock_id",
            row.getString("id"),
            "kind",
            kind,
            "quantityKg",
            Json.string(quantity),
            "created_at",
            LocalStore.now()),
        actor.id,
        Json.nullable(row, "warehouse_id"),
        row.getString("id"));
  }

  List<JSONObject> history(String stock, String kind) throws Exception {
    List<JSONObject> result = new ArrayList<>();
    for (var row : store.all(kind)) if (stock.equals(row.optString("stock_id"))) result.add(row);
    return result;
  }

  JSONObject condition(Access actor, String stock, JSONObject body) throws Exception {
    JSONObject row = actor.own(stock);
    String condition = body.optString("condition", "UNKNOWN");
    if (!Set.of(
            "NORMAL",
            "COLOR_CHANGED",
            "UNUSUAL_SMELL",
            "VISIBLE_DAMAGE",
            "PESTS",
            "SPOILAGE",
            "EXCESS_MOISTURE",
            "UNKNOWN")
        .contains(condition)) throw new NativeFailure(400, "Unknown reported condition");
    BigDecimal temperature = Json.decimal(body, "temperatureCelsius"),
        humidity = Json.decimal(body, "humidityPercent");
    if (humidity != null && (humidity.signum() < 0 || humidity.compareTo(new BigDecimal("100")) > 0)
        || temperature != null
            && (temperature.compareTo(new BigDecimal("-100")) < 0
                || temperature.compareTo(new BigDecimal("100")) > 0))
      throw new NativeFailure(400, "Measurement outside allowed range");
    store.save(
        "conditions",
        Json.obj(
            "stock_id",
            stock,
            "condition",
            condition,
            "notes",
            body.optString("notes"),
            "temperatureCelsius",
            Json.string(temperature),
            "humidityPercent",
            Json.string(humidity),
            "review_on",
            body.opt("reviewOn"),
            "observed_at",
            LocalStore.now()),
        actor.id,
        Json.nullable(row, "warehouse_id"),
        stock);
    row.put("version", row.optInt("version") + 1);
    store.update(row);
    return row;
  }

  JSONObject expense(Access actor, String stock, JSONObject body) throws Exception {
    JSONObject row = actor.own(stock);
    if (Json.kg(row).signum() == 0)
      throw new NativeFailure(409, "No remaining stock for expense allocation");
    BigDecimal expense = Json.money(body, "amountBdt");
    if (expense == null) throw new NativeFailure(400, "Amount required");
    OwnedStock model = new OwnedStock(Json.kg(row), Json.paisa(row, "remaining_cost_paisa"));
    model.addExpense(expense);
    row.put("remaining_cost_paisa", Json.paisa(model.getRemainingCost()))
        .put("version", row.optInt("version") + 1);
    store.update(row);
    recordExpense(actor,stock,Json.text(body,"category"),expense,body.optBoolean("paid"),date(body,"spentOn",true),body.opt("description"));
    return detail(actor, stock);
  }

  private void recordExpense(Access actor,String stock,String category,BigDecimal expense,boolean paid,String spentOn,Object description)
      throws Exception {
    store.save(
        "product-expenses",
        Json.obj(
            "stock_id",
            stock,
            "category",
            category,
            "amountBdt",
            Json.string(expense),
            "amount_paisa",
            Json.paisa(expense),
            "paid",
            paid,
            "spent_on",
            spentOn,
            "description",
            description,
            "created_at",
            LocalStore.now()),
        actor.id,
        null,
        stock);
  }

  JSONObject attest(Access actor, String stock, JSONObject body) throws Exception {
    JSONObject row = actor.own(stock);
    if (!body.optBoolean("allApplicableCostsRecorded"))
      throw new NativeFailure(400, "Explicit completeness confirmation is required");
    Json.text(body, "reason");
    boolean acquired = !row.isNull("acquisition_paisa");
    for (var expense : history(stock, "product-expenses"))
      if (Set.of("ACQUISITION", "PRODUCTION").contains(expense.optString("category")))
        acquired = true;
    if (!acquired) throw new NativeFailure(400, "Record acquisition or production expense first");
    row.put("costs_complete", 1).put("version", row.optInt("version") + 1);
    store.update(row);
    return detail(actor, stock);
  }

  JSONObject sell(Access actor, String stock, JSONObject body) throws Exception {
    JSONObject row = actor.own(stock);
    if (!row.isNull("unit_id")) actor.ownerWarehouse(row.getString("warehouse_id"));
    for (var condition : history(stock, "conditions")) {
      if (Set.of("SPOILAGE", "UNUSUAL_SMELL", "PESTS").contains(condition.optString("condition")))
        throw new NativeFailure(
            409, "Reported condition blocks sale; record a new physical assessment");
      break;
    }
    BigDecimal quantity = Json.quantity(body, "quantityKg"),
        price = Json.decimal(body, "priceBdtPerKg");
    if (price == null || price.signum() < 0)
      throw new NativeFailure(400, "Valid sale price required");
    Checks.rate(price);
    OwnedStock model = new OwnedStock(Json.kg(row), Json.paisa(row, "remaining_cost_paisa"));
    long committed=new NativeBooking(store,domain,null).committed(stock,null);
    if (Json.grams(quantity)>row.getLong("remaining_grams")-committed)
      throw new NativeFailure(409,"Some stock is committed to a pending warehouse transfer");
    BigDecimal allocated = model.sell(quantity),
        revenue = Checks.roundedMoney(price.multiply(quantity));
    BigDecimal transport = Json.money(body, "transportBdt"),
        handling = Json.money(body, "handlingBdt"),
        other = Json.money(body, "otherBdt");
    boolean complete =
        row.optInt("costs_complete") == 1 && transport != null && handling != null && other != null;
    BigDecimal profit =
        complete
            ? new ProfitAnalysis(
                    revenue,
                    allocated,
                    BigDecimal.ZERO,
                    transport,
                    handling.add(other),
                    "Explicit recorded personal-stock sale costs")
                .getNetProfit()
            : null;
    String sold = date(body, "soldOn", true);
    if (sold.compareTo(row.getString("stored_on")) < 0)
      throw new NativeFailure(400, "Sale predates storage");
    for (var previous : history(stock, "personal-sales")) {
      if (sold.compareTo(previous.getString("sold_on")) < 0)
        throw new NativeFailure(400, "Sales must be chronological");
      break;
    }
    store.save(
        "personal-sales",
        Json.obj(
            "stock_id",
            stock,
            "quantityKg",
            Json.string(quantity),
            "quantity_grams",
            Json.grams(quantity),
            "priceBdtPerKg",
            Json.string(price),
            "revenueBdt",
            Json.string(revenue),
            "revenue_paisa",
            Json.paisa(revenue),
            "allocatedCostBdt",
            Json.string(allocated),
            "allocated_cost_paisa",
            Json.paisa(allocated),
            "sellingCostBdt",
            transport == null || handling == null || other == null
                ? null
                : Json.string(transport.add(handling).add(other)),
            "profitBdt",
            Json.string(profit),
            "profit_paisa",
            profit == null ? null : profit.movePointRight(2).longValueExact(),
            "sold_on",
            sold,
            "buyer",
            body.opt("buyer"),
            "created_at",
            LocalStore.now()),
        actor.id,
        Json.nullable(row, "warehouse_id"),
        stock);
    row.put("remaining_grams", model.getRemainingKg().movePointRight(3).longValueExact())
        .put("remaining_cost_paisa", Json.paisa(model.getRemainingCost()))
        .put("version", row.optInt("version") + 1);
    store.update(row);
    movement(actor, row, "SALE", quantity);
    return detail(actor, stock);
  }

  JSONObject decorate(JSONObject row) throws Exception {
    row.put("product_name", store.get(row.getString("product_id")).optString("name"));
    long committed = new NativeBooking(store,domain,null).committed(row.getString("id"),null);
    row.put("committedQuantityKg",BigDecimal.valueOf(committed,3).toPlainString())
        .put("availableQuantityKg",Json.kg(row).subtract(BigDecimal.valueOf(committed,3)).toPlainString())
        .put("quantityKg", Json.string(Json.kg(row)))
        .put("remainingInvestmentBdt", Json.string(Json.paisa(row, "remaining_cost_paisa")))
        .put(
            "daysStored",
            java.time.temporal.ChronoUnit.DAYS.between(
                LocalDate.parse(row.getString("stored_on")), LocalStore.today()))
        .put("storageContext", row.isNull("unit_id") ? "PERSONAL" : "OWN_COMMERCIAL");
    String place =
        row.isNull("location_id") ? row.optString("unit_id") : row.getString("location_id");
    var location = store.get(place);
    row.put("storage_name", location.optString("name", location.optString("code")))
        .put(
            row.isNull("unit_id") ? "location_name" : "unit_name",
            location.optString("name", location.optString("code")));
    return row;
  }

  JSONObject detail(Access actor, String stock) throws Exception {
    JSONObject row = decorate(actor.own(stock));
    List<JSONObject> observations = history(stock, "conditions"),
        sales = history(stock, "personal-sales");
    BigDecimal revenue = BigDecimal.ZERO, profit = BigDecimal.ZERO, unpaid = BigDecimal.ZERO;
    boolean complete = true;
    for (var sale : sales) {
      revenue =
          revenue.add(
              new BigDecimal(
                  sale.optString("revenueBdt", Json.string(Json.paisa(sale, "revenue_paisa")))));
      BigDecimal value = Json.paisa(sale, "profit_paisa");
      if (value == null) complete = false;
      else profit = profit.add(value);
    }
    for (var expense : history(stock, "product-expenses"))
      if (!expense.optBoolean("paid") && expense.optInt("paid") != 1)
        unpaid = unpaid.add(Json.paisa(expense, "amount_paisa"));
    row.put("conditions", Json.array(observations))
        .put("expenses", Json.array(history(stock, "product-expenses")))
        .put("sales", Json.array(sales))
        .put("movements", Json.array(history(stock, "owned-movements")))
        .put("salesRevenueBdt", Json.string(revenue))
        .put("realizedProfitBdt", complete ? Json.string(profit) : JSONObject.NULL)
        .put("outstandingExpenseBdt", Json.string(unpaid))
        .put(
            "costCompleteness",
            row.optInt("costs_complete") == 1 && complete
                ? "RECORDED_COMPLETE"
                : "INCOMPLETE_EXPENSES")
        .put(
            "attention",
            observations.isEmpty()
                ? "CONDITION_UNKNOWN"
                : observations.get(0).optString("condition").equals("NORMAL")
                    ? "NO_REPORTED_ISSUE"
                    : "ATTENTION_NEEDED");
    return row;
  }
}
