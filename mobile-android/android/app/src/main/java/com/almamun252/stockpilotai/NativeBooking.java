package com.almamun252.stockpilotai;

import android.database.sqlite.SQLiteDatabase;
import bd.edu.diu.stockpilot.domain.billing.StorageRate;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.service.BookingTerms;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.json.*;

final class NativeBooking {
  private final LocalStore store;
  private final DomainBridge domain;
  private final WarehouseOperations warehouse;

  NativeBooking(LocalStore store, DomainBridge domain, WarehouseOperations warehouse) {
    this.store = store;
    this.domain = domain;
    this.warehouse = warehouse;
  }

  static void initialize(SQLiteDatabase db) {
    db.execSQL(
        "CREATE TABLE booking_plans(request_id TEXT PRIMARY KEY REFERENCES entities(id),"
            + " source_stock_id TEXT REFERENCES entities(id), data TEXT NOT NULL)");
    db.execSQL("CREATE INDEX booking_source ON booking_plans(source_stock_id)");
    db.execSQL(
        "CREATE TABLE booking_events(sequence INTEGER PRIMARY KEY, request_id TEXT NOT NULL"
            + " REFERENCES booking_plans(request_id), actor TEXT NOT NULL REFERENCES users(id),"
            + " event TEXT NOT NULL, created_at TEXT NOT NULL, data TEXT NOT NULL)");
  }

  JSONObject plan(String id) throws Exception {
    var db = store.getReadableDatabase();
    if (db.getVersion() < 4) return new JSONObject();
    try (var cursor =
        db.rawQuery("SELECT data FROM booking_plans WHERE request_id=?", new String[] {id})) {
      return cursor.moveToFirst() ? new JSONObject(cursor.getString(0)) : new JSONObject();
    }
  }

  static BookingTerms terms(JSONObject body) throws Exception {
    return new BookingTerms(
        Json.quantity(body, "quantityKg"),
        LocalDate.parse(Json.text(body, "arrivalOn")),
        BookingTerms.extensionDays(body.opt("durationDays")),
        StorageType.valueOf(Json.text(body, "storageType")));
  }

  private void save(String id, JSONObject plan) {
    store
        .getWritableDatabase()
        .execSQL(
            """
            INSERT INTO booking_plans(request_id,source_stock_id,data) VALUES(?,?,?)
            ON CONFLICT(request_id) DO UPDATE SET data=excluded.data
            """,
            new Object[] {id, plan.optString("sourceStockId", null), plan.toString()});
  }

  void event(String id, String actor, String action, JSONObject details) {
    store
        .getWritableDatabase()
        .execSQL(
            "INSERT INTO booking_events(request_id,actor,event,created_at,data) VALUES(?,?,?,?,?)",
            new Object[] {id, actor, action, LocalStore.now(), details.toString()});
  }

  long committed(String stock, String excluding) throws Exception {
    var db = store.getReadableDatabase();
    if (db.getVersion() < 4) return 0L;
    long grams = 0;
    try (var cursor =
        db.rawQuery(
            "SELECT request_id,data FROM booking_plans WHERE source_stock_id=? AND request_id<>?",
            new String[] {stock, excluding == null ? "" : excluding})) {
      while (cursor.moveToNext()) {
        String state = store.get(cursor.getString(0)).optString("status");
        if (Set.of("SUBMITTED", "APPROVED").contains(state)) {
          grams =
              Math.addExact(
                  grams,
                  Json.grams(
                      terms(new JSONObject(cursor.getString(1)).getJSONObject("terms"))
                          .quantity()));
        }
      }
    }
    return grams;
  }

  private StorageRate rateModel(JSONObject row, String unit) throws Exception {
    return new StorageRate(
        row.getString("id"),
        unit,
        Instant.parse(row.getString("effective_from")),
        BillingPeriod.valueOf(row.getString("period")),
        BigDecimal.valueOf(row.getLong("base_micros_per_kg"), 6),
        BigDecimal.valueOf(row.getLong("energy_micros_per_kg"), 6),
        BigDecimal.valueOf(row.getLong("ventilation_micros_per_kg"), 6));
  }

  private JSONObject rateAt(String unit, LocalDate date) throws Exception {
    JSONObject chosen = null;
    Instant starts = date.atStartOfDay(BookingTerms.DHAKA).toInstant();
    for (var row : store.all("rates")) {
      if (!unit.equals(row.optString("storage_unit_id", row.optString("storageUnitId")))) continue;
      Instant effective = Instant.parse(row.getString("effective_from"));
      if (!effective.isAfter(starts)
          && (chosen == null
              || effective.isAfter(Instant.parse(chosen.getString("effective_from")))))
        chosen = row;
    }
    return chosen;
  }

  Object read(Access actor, String route, JSONObject query) throws Exception {
    String id = route.substring("/v10/bookings/".length());
    if (id.equals("options")) {
      return Json.array(
          options(
              Json.text(query, "productId"),
              Json.text(query, "warehouseId"),
              Json.quantity(query, "quantityKg"),
              LocalDate.parse(Json.text(query, "arrivalOn")),
              BookingTerms.extensionDays(query.opt("durationDays"))));
    }
    return detail(actor, id);
  }

  private List<JSONObject> options(
      String productId, String warehouseId, BigDecimal quantity, LocalDate date, int days)
      throws Exception {
    if (!store.kind(productId).equals("products") || !store.kind(warehouseId).equals("warehouses"))
      fail("Choose a product and warehouse");
    List<JSONObject> result = new ArrayList<>();
    var product = store.get(productId);
    if (!product.optBoolean("active", true)
        || !store.get(warehouseId).optBoolean("active", true)
        || !store.get(product.getString("categoryId")).optBoolean("active", true)) return result;
    var crop = domain.product(product);
    for (var row : store.all("storage-units")) {
      if (!warehouseId.equals(row.optString("warehouseId")) || !row.optBoolean("active", true))
        continue;
      var unit = domain.unit(row);
      if (!unit.isCompatible(crop)) continue;
      var terms = new BookingTerms(quantity, date, days, unit.getStorageType());
      BigDecimal available = unit.getCapacityKg().subtract(domain.occupied(unit.getId()));
      JSONObject rate = rateAt(unit.getId(), date);
      JSONObject quote =
          rate == null
              ? new JSONObject()
              : new JSONObject(terms.quote(unit, rateModel(rate, unit.getId()), available));
      quote
          .put("unitId", unit.getId())
          .put("unitName", row.optString("code"))
          .put("storageType", unit.getStorageType().name())
          .put("availableKg", available.toPlainString())
          .put("canFit", available.compareTo(quantity) >= 0);
      result.add(quote);
    }
    result.sort(Comparator.comparing(item -> item.optString("unitName")));
    return result;
  }

  private JSONObject quote(String product, String warehouseId, BookingTerms terms, String unit)
      throws Exception {
    for (var item :
        options(product, warehouseId, terms.quantity(), terms.arrival(), terms.days())) {
      if (terms.type().name().equals(item.optString("storageType"))
          && item.optBoolean("canFit")
          && (unit.isEmpty() || unit.equals(item.optString("unitId")))) return item;
    }
    fail("No compatible storage unit has enough available space");
    return new JSONObject();
  }

  private JSONObject detail(Access actor, String id) throws Exception {
    if (!store.kind(id).equals("storage-requests")) Access.deny();
    JSONObject request = actor.require(id), result = plan(id);
    if (result.has("phase")) {
      JSONArray history = new JSONArray();
      try (var cursor =
          store
              .getReadableDatabase()
              .rawQuery(
                  "SELECT event,created_at,data FROM booking_events WHERE request_id=? ORDER BY"
                      + " sequence",
                  new String[] {id})) {
        while (cursor.moveToNext())
          history.put(
              Json.obj(
                  "event",
                  cursor.getString(0),
                  "occurredAt",
                  cursor.getString(1),
                  "details",
                  new JSONObject(cursor.getString(2))));
      }
      result.put("history", history);
      if (result.has("batchId"))
        result.put(
            "remainingQuantityKg", Json.kg(store.get(result.getString("batchId"))).toPlainString());
    }
    return result
        .put("id", id)
        .put("status", request.getString("status"))
        .put("productId", request.getString("productId"))
        .put("ownerId", request.optString("ownerId", request.optString("owner_id")))
        .put("warehouseId", request.getString("warehouseId"));
  }

  private JSONObject source(
      Access actor, String id, String product, BigDecimal quantity, String excluding)
      throws Exception {
    if (!store.kind(id).equals("owned")) Access.deny();
    var row = actor.own(id);
    if (!product.equals(row.optString("product_id")) || row.isNull("location_id")) Access.deny();
    if (Json.grams(quantity) > row.getLong("remaining_grams") - committed(id, excluding))
      fail("Requested transfer exceeds available personal stock");
    return row;
  }

  private static String bounded(JSONObject data, String key, int length) {
    String value = data.optString(key, "").strip();
    if (value.length() > length)
      throw new NativeFailure(400, "Booking notes or packaging description is too long");
    return value;
  }

  Object write(Access actor, String route, JSONObject body) throws Exception {
    if (route.equals("/v10/bookings")) return submit(actor, body);
    String[] path = route.split("/");
    if (path.length != 5 || !store.kind(path[3]).equals("storage-requests")) Access.deny();
    return action(actor, path[3], path[4], body);
  }

  private JSONObject submit(Access actor, JSONObject body) throws Exception {
    if (!Set.of("FARMER", "TRADER").contains(actor.role)) Access.deny();
    BookingTerms terms = terms(body);
    terms.validateArrival(LocalStore.today());
    String product = Json.text(body, "productId"),
        warehouseId = Json.text(body, "warehouseId"),
        stock = body.optString("sourceStockId", "");
    JSONObject quote = quote(product, warehouseId, terms, body.optString("unitId", ""));
    JSONObject source =
        stock.isEmpty() ? new JSONObject() : source(actor, stock, product, terms.quantity(), null);
    JSONObject intake = new JSONObject(body.toString());
    if (!stock.isEmpty()) {
      if (!source.isNull("origin_on")) intake.put("harvestOn", source.getString("origin_on"));
      intake.put("supplierLotReference", "Registered personal stock");
    }
    JSONObject request = warehouse.submit(actor, intake);
    String id = request.getString("id");
    var plan =
        Json.obj(
            "phase",
            "SUBMITTED",
            "terms",
            new JSONObject(terms.details()),
            "quote",
            quote,
            "packaging",
            bounded(body, "packaging", 200),
            "declaredCondition",
            bounded(body, "declaredCondition", 80));
    if (!stock.isEmpty())
      plan.put("sourceStockId", stock)
          .put(
              "costsComplete",
              source.optBoolean("costs_complete") || source.optInt("costs_complete") == 1);
    save(id, plan);
    event(id, actor.id, "BOOKING_SUBMITTED", plan);
    return detail(actor, id);
  }

  private JSONObject action(Access actor, String id, String action, JSONObject body)
      throws Exception {
    JSONObject request = actor.require(id), plan = plan(id);
    String warehouseId = request.getString("warehouseId"), product = request.getString("productId");
    switch (action) {
      case "accept", "decline", "extend", "accept-extension", "decline-extension" -> actor.own(id);
      case "arrive", "allocate" -> actor.operator(warehouseId);
      case "consent", "propose", "approve-extension", "reject-extension", "revise-extension" ->
          actor.manager(warehouseId);
      default -> fail("Unknown booking action");
    }
    if (!Set.of("accept", "decline", "extend", "accept-extension", "decline-extension")
            .contains(action)
        && !store.get(warehouseId).optBoolean("active", true)) fail("Warehouse is inactive");
    if (!plan.has("phase")) fail("Booking details are unavailable for this legacy request");
    String phase = plan.getString("phase");
    BookingTerms terms = terms(plan.getJSONObject("terms"));
    JSONObject event = new JSONObject();
    if (action.equals("extend") || action.endsWith("extension")) {
      extension(actor, request, plan, action, body, event);
    } else if ("allocate".equals(action)) {
      require(request.optString("status"), "APPROVED");
      require(phase, "ARRIVED");
      String unit = Json.text(body, "unitId");
      var eligible = warehouse.allocations(actor, id).getJSONArray("items");
      boolean match = false;
      for (int i = 0; i < eligible.length(); i++)
        if (unit.equals(eligible.getJSONObject(i).optString("unitId"))) match = true;
      if (!match) fail("Storage unit no longer has enough compatible space");
      plan.put("allocatedUnitId", unit);
      event.put("unitId", unit);
    } else {
      require(request.optString("status"), "SUBMITTED");
      switch (action) {
        case "consent" -> {
          require(phase, "SUBMITTED");
          quote(product, warehouseId, terms, "");
          phase = "CONSENTED";
        }
        case "propose" -> {
          require(phase, "SUBMITTED", "CONSENTED", "PROPOSED");
          BookingTerms revised = terms(body);
          revised.validateArrival(LocalStore.today());
          if (revised.quantity().compareTo(Json.quantity(request, "quantityKg")) > 0)
            fail("Proposed quantity exceeds the original request");
          event
              .put("terms", new JSONObject(revised.details()))
              .put("quote", quote(product, warehouseId, revised, body.optString("unitId", "")));
          plan.put("proposal", new JSONObject(event.toString()));
          phase = "PROPOSED";
        }
        case "accept" -> {
          require(phase, "PROPOSED");
          JSONObject proposal = plan.getJSONObject("proposal");
          terms = terms(proposal.getJSONObject("terms"));
          terms.validateArrival(LocalStore.today());
          quote(product, warehouseId, terms, "");
          if (plan.has("sourceStockId"))
            source(actor, plan.getString("sourceStockId"), product, terms.quantity(), id);
          plan.put("terms", proposal.get("terms")).put("quote", proposal.get("quote"));
          plan.remove("proposal");
          phase = "CONSENTED";
        }
        case "decline" -> {
          require(phase, "PROPOSED");
          warehouse.cancel(actor, id, Json.obj("reason", "Customer declined the revised booking"));
        }
        case "arrive" -> {
          require(phase, "CONSENTED");
          plan.put("arrivedAt", LocalStore.now());
          phase = "ARRIVED";
        }
      }
    }
    plan.put("phase", phase);
    save(id, plan);
    event(id, actor.id, action.toUpperCase(Locale.ROOT), event.put("phase", phase));
    return detail(actor, id);
  }

  private void extension(
      Access actor,
      JSONObject request,
      JSONObject plan,
      String action,
      JSONObject input,
      JSONObject event)
      throws Exception {
    require(plan.optString("phase"), "STORED");
    JSONObject batch = store.get(plan.getString("batchId"));
    if (Json.kg(batch).signum() <= 0) fail("There is no remaining stock to extend");
    JSONObject prior = plan.optJSONObject("extension");
    String state = prior == null ? "" : prior.optString("status");
    if (action.equals("extend") && Set.of("REQUESTED", "PROPOSED").contains(state))
      fail("An extension is already awaiting a decision");
    if (Set.of("approve-extension", "reject-extension", "revise-extension").contains(action))
      require(state, "REQUESTED");
    if (Set.of("accept-extension", "decline-extension").contains(action))
      require(state, "PROPOSED");
    int days =
        BookingTerms.extensionDays(
            Set.of("extend", "revise-extension").contains(action)
                ? input.opt("additionalDays")
                : prior.opt("additionalDays"));
    var unit = domain.unit(store.get(batch.getString("unitId")));
    var terms =
        new BookingTerms(
            Json.kg(batch),
            LocalDate.parse(plan.getString("collectionOn")),
            days,
            unit.getStorageType());
    var rate = rateModel(store.get(batch.getString("rateId")), unit.getId());
    String next =
        switch (action) {
          case "extend" -> "REQUESTED";
          case "revise-extension" -> "PROPOSED";
          case "approve-extension", "accept-extension" -> "APPROVED";
          default -> "DECLINED";
        };
    event
        .put("status", next)
        .put("additionalDays", days)
        .put("collectionOn", terms.collection().toString())
        .put("quote", new JSONObject(terms.quote(unit, rate, BigDecimal.ZERO)))
        .put("reason", bounded(input, "reason", 254));
    plan.put("extension", new JSONObject(event.toString()));
    if (next.equals("APPROVED")) plan.put("collectionOn", terms.collection().toString());
    if (!next.equals("REQUESTED"))
      notice(
          request.optString("ownerId", request.optString("owner_id")),
          request.getString("id"),
          "BOOKING_EXTENSION_" + next,
          LocalStore.now());
  }

  void remind(Access actor) throws Exception {
    var db = store.getReadableDatabase();
    if (db.getVersion() < 4 || !Set.of("FARMER", "TRADER").contains(actor.role)) return;
    try (var cursor =
        db.rawQuery(
            "SELECT p.request_id,p.data FROM booking_plans p JOIN entities e ON e.id=p.request_id"
                + " WHERE e.owner=?",
            new String[] {actor.id})) {
      while (cursor.moveToNext()) {
        JSONObject plan = new JSONObject(cursor.getString(1));
        String id = cursor.getString(0),
            phase = plan.optString("phase"),
            status = store.get(id).optString("status");
        if (phase.equals("CONSENTED") && status.equals("SUBMITTED")) {
          LocalDate due = terms(plan.getJSONObject("terms")).arrival();
          if (!due.isBefore(LocalStore.today()) && !due.isAfter(LocalStore.today().plusDays(2)))
            notice(actor.id, id, "BOOKING_ARRIVAL_DUE", due.toString());
        } else if (phase.equals("STORED")
            && Json.kg(store.get(plan.getString("batchId"))).signum() > 0) {
          LocalDate due = LocalDate.parse(plan.getString("collectionOn"));
          if (due.isBefore(LocalStore.today()))
            notice(actor.id, id, "BOOKING_COLLECTION_OVERDUE", due.toString());
          else if (!due.isAfter(LocalStore.today().plusDays(3)))
            notice(actor.id, id, "BOOKING_COLLECTION_DUE", due.toString());
        }
      }
    }
  }

  private void notice(String actor, String request, String code, String date) throws Exception {
    String key = request + ":" + code + ":" + date;
    for (var row : store.all("notifications")) if (key.equals(row.optString("dedupeKey"))) return;
    store.save(
        "notifications",
        Json.obj(
            "message",
            code,
            "event",
            code,
            "entity_id",
            request,
            "dedupeKey",
            key,
            "created_at",
            LocalStore.now()),
        actor,
        null,
        request);
  }

  BigDecimal transfer(JSONObject plan, String request, String actor, BigDecimal moved)
      throws Exception {
    String source = plan.getString("sourceStockId");
    JSONObject stock = store.get(source);
    long remaining = stock.getLong("remaining_grams"), grams = Json.grams(moved);
    if (grams > remaining - committed(source, request))
      fail("Transfer exceeds available personal stock");
    BigDecimal allocation =
        BookingTerms.transferCost(Json.kg(stock), Json.paisa(stock, "remaining_cost_paisa"), moved);
    stock
        .put("remaining_grams", remaining - grams)
        .put(
            "remaining_cost_paisa", stock.getLong("remaining_cost_paisa") - Json.paisa(allocation));
    store.update(stock);
    plan.put(
        "costsComplete", stock.optBoolean("costs_complete") || stock.optInt("costs_complete") == 1);
    event(
        request,
        actor,
        "TRANSFER_COMPLETED",
        Json.obj(
            "quantityKg", moved.toPlainString(), "allocatedCostBdt", allocation.toPlainString()));
    return allocation;
  }

  void stored(Access actor, JSONObject plan, String request, JSONObject batch) throws Exception {
    if (plan.length() == 0) return;
    plan.put("phase", "STORED")
        .put("batchId", batch.getString("id"))
        .put("storedOn", LocalStore.today().toString())
        .put(
            "collectionOn",
            LocalStore.today().plusDays(terms(plan.getJSONObject("terms")).days()).toString())
        .put("actualRateId", batch.getString("rateId"));
    save(request, plan);
    event(
        request,
        actor.id,
        "BOOKING_STORED",
        Json.obj(
            "quantityKg",
            batch.getString("remainingQuantityKg"),
            "collectionOn",
            plan.getString("collectionOn")));
  }

  private static void require(String value, String... allowed) {
    if (!List.of(allowed).contains(value))
      fail("Action is unavailable in the current booking stage");
  }

  private static void fail(String message) {
    throw new NativeFailure(409, message);
  }
}
