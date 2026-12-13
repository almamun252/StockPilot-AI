package com.almamun252.stockpilotai;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import java.math.*;
import java.util.*;
import org.json.*;

/**
 * A bounded native use-case boundary. UI requests never contain SQL or trusted actor identities.
 */
final class LocalApi {
  final LocalStore store;
  final LocalAuth auth;
  final DomainBridge domain;
  final OwnedOperations owned;
  final WarehouseOperations warehouse;
  final MarketOperations market;
  final NativeReports reports;
  final NativeCare care;
  final NativeProductChat chats;
  final NativeBooking bookings;

  LocalApi(Context context) {
    this(context, 5);
  }

  LocalApi(Context context, int schemaVersion) {
    store = new LocalStore(context, schemaVersion);
    auth = new LocalAuth(context, store);
    domain = new DomainBridge(store);
    owned = new OwnedOperations(store, domain);
    warehouse = new WarehouseOperations(store, domain);
    market = new MarketOperations(store, domain, owned, warehouse);
    reports = new NativeReports(store);
    care = new NativeCare(store);
    chats = new NativeProductChat(this);
    bookings = new NativeBooking(store,domain,warehouse);
  }

  synchronized Object request(String method, String path, JSONObject body, String key, long version)
      throws Exception {
    if (!Set.of("GET", "POST", "PUT", "PATCH", "DELETE").contains(method)
        || !path.startsWith("/")
        || path.length() > 3000) throw new NativeFailure(400, "Invalid local request");
    Uri uri = Uri.parse(path);
    JSONObject query = new JSONObject();
    for (String name : uri.getQueryParameterNames()) query.put(name, uri.getQueryParameter(name));
    String route = normalize(uri.getPath());
    if (body == null) body = new JSONObject();
    if (route.equals("/auth/login") && method.equals("POST")) return auth.login(body);
    if (route.equals("/auth/register") && method.equals("POST")) return auth.register(body);
    if (route.equals("/auth/password-policy"))
      return Json.obj("minLength", 6, "maxLength", 128, "minimumLength", 6, "maximumLength", 128);
    if (route.equals("/demo/status")) return demo();
    if (route.equals("/auth/csrf"))
      return Json.obj("token", "native-private-bridge", "headerName", "X-Native-Bridge");
    if (route.equals("/auth/logout") && method.equals("POST")) {
      auth.logout();
      return new JSONObject();
    }
    Access actor = new Access(store, auth.current());
    if (Set.of("MARKET_REPRESENTATIVE", "MARKET_ADMIN").contains(actor.role)
        && !route.startsWith("/auth/")
        && !route.startsWith("/v5/")
        && !route.equals("/workspace")
        && !route.startsWith("/workspace/lookup")
        && !route.equals("/v4/market-prices")
        && !route.equals("/v4/market-comparisons")
        && !(actor.role.equals("MARKET_ADMIN") && route.startsWith("/users"))
        && !route.equals("/market-analysis")
        && !route.startsWith("/market-prices")
        && !route.startsWith("/forecasts")
        && !route.equals("/forecast-evaluations")
        && !route.equals("/me")
        && !route.startsWith("/products")
        && !route.startsWith("/product-categories")
        && !route.startsWith("/markets"))
      throw new NativeFailure(403, "Market representative workspace only");
    if (route.equals("/auth/me")) return actor.user;
    if (route.equals("/auth/logout") && method.equals("POST")) {
      auth.logout();
      return new JSONObject();
    }
    if (route.equals("/mobile/reset") && method.equals("POST")) {
      actor.admin();
      if (!body.optString("confirmation").equals("RESET"))
        throw new NativeFailure(400, "Type RESET to erase local demo changes and personal keys");
      store.reset();
      auth.logout();
      return Json.obj("reset", true);
    }
    if (route.startsWith("/v5/"))
      return new NativeMarketApi(this).request(actor, method, route, query, body, key);
    if (route.equals("/v12/chats") || route.startsWith("/v12/chats/")) return chats.request(actor,method,route,query,body);
    if (method.equals("GET")) {
      if (route.startsWith("/v10/product-overview/")) return new NativeProductOverview(this).read(actor,route,query);
      if (route.startsWith("/v10/bookings/")) return bookings.read(actor,route,query);
      if (route.startsWith("/notifications")) bookings.remind(actor);
      return read(actor, route, query);
    }
    if (method.equals("POST") && route.equals("/v4/registration-cost-preview"))
      return new NativeExperience(store).registrationCosts(body);
    // Gemini requests run outside SQLite write transactions. No offline workflow invokes these
    // implicitly.
    if (route.startsWith("/guidance/")) {
      String[] parts = route.split("/");
      return care.generate(actor, parts[2], parts[3], body);
    }
    if (route.endsWith("/product-care")
        || route.endsWith("/business-insight")
        || route.endsWith("/ai-explanation"))
      return care.generate(
          actor,
          route.endsWith("/product-care")
              ? "PRODUCT"
              : route.endsWith("/business-insight") ? "BUSINESS" : "PROJECTION",
          route.split("/")[route.split("/").length - 2],
          body);
    if (method.equals("POST") && route.equals("/me/ai-settings/models")) return care.discover(actor,body);
    if (method.equals("POST") && route.equals("/me/ai-settings/test")) return care.test(actor,body);
    if (route.equals("/me/ai-settings")) return care.configure(actor,method,body);
    SQLiteDatabase db = store.getWritableDatabase();
    db.beginTransaction();
    try {
      actor = new Access(store, auth.current());
      authorizeTarget(actor, route, body);
      if (key == null || key.length() < 8 || key.length() > 128)
        throw new NativeFailure(400, "A local mutation key is required");
      String fingerprint = auth.digest(method + route + body.toString());
      try (Cursor cursor =
          db.rawQuery(
              "SELECT fingerprint,result FROM receipts WHERE actor=? AND request_key=?",
              new String[] {actor.id, key})) {
        if (cursor.moveToFirst()) {
          if (!fingerprint.equals(cursor.getString(0)))
            throw new NativeFailure(409, "Mutation key was already used with different input");
          return new JSONObject(cursor.getString(1)).get("value");
        }
      }
      Object result = write(actor, method, route, body, version);
      db.execSQL(
          "INSERT INTO receipts VALUES(?,?,?,?)",
          new Object[] {actor.id, key, fingerprint, Json.obj("value", result).toString()});
      store.audit(actor.id, method + " " + route);
      db.setTransactionSuccessful();
      return result;
    } finally {
      db.endTransaction();
    }
  }

  void authorizeTarget(Access actor, String route, JSONObject body) throws Exception {
    String[] parts = route.substring(1).split("/");
    for (String part : parts)
      if (part.matches("[0-9a-fA-F-]{36}") && !store.kind(part).isEmpty()) actor.require(part);
    for (String name :
        List.of("batchId", "requestId", "releaseId", "stockId", "invoiceId", "intentId"))
      if (body.has(name) && !body.isNull(name)) actor.require(body.getString(name));
    if (route.startsWith("/users")) actor.marketAdmin();
  }

  String normalize(String path) {
    return path.replace("/v3/stocks", "/owned-products")
        .replace("/v3/locations", "/personal-storage-locations")
        .replace("/v3/owned-units", "/owned-storage-units")
        .replace("/v3/product-summary", "/owned-products/summary")
        .replace("/projection", "/profit-projection")
        .replace("/cost-attestation", "/cost-completeness")
        .replace("/business", "/business-summary")
        .replace("/v3/", "/");
  }

  JSONObject demo() throws Exception {
    JSONArray accounts = new JSONArray();
    String[][] roles = {
      {"SYSTEM_ADMIN", "Administrator", "admin"},
      {"WAREHOUSE_MANAGER", "Warehouse Owner & Manager", "manager"},
      {"WAREHOUSE_STAFF", "Warehouse Staff", "staff"},
      {"FARMER", "Farmer", "farmer"},
      {"TRADER", "Trader", "trader"},
      {
        store.getReadableDatabase().getVersion() >= 3 ? "MARKET_ADMIN" : "MARKET_REPRESENTATIVE",
        store.getReadableDatabase().getVersion() >= 3
            ? "Market Administrator"
            : "Market Representative",
        "market"
      }
    };
    for (String[] row : roles)
      accounts.put(
          Json.obj(
              "role",
              row[0],
              "label",
              row[1],
              "email",
              row[2] + "@stockpilot.demo",
              "password",
              "Demo@123"));
    return Json.obj(
        "enabled",
        true,
        "password",
        "Demo@123",
        "emails",
        new JSONArray(
            List.of(
                "admin@stockpilot.demo",
                "manager@stockpilot.demo",
                "staff@stockpilot.demo",
                "farmer@stockpilot.demo",
                "trader@stockpilot.demo",
                "market@stockpilot.demo")),
        "marketRole",
        store.getReadableDatabase().getVersion() >= 3 ? "MARKET_ADMIN" : "MARKET_REPRESENTATIVE",
        "demoMode",
        true,
        "accounts",
        accounts,
        "marketDataLabel",
        "SIMULATED");
  }

  String kind(String resource) {
    return switch (resource) {
      case "market-prices" -> "observations";
      case "quality-inspections" -> "quality";
      default -> resource;
    };
  }

  Object page(List<JSONObject> list, JSONObject query) throws Exception {
    int size = Math.max(1, Math.min(100, query.optInt("size", 20))),
        page = Math.max(0, query.optInt("page")),
        start = (int) Math.min(list.size(), (long) page * size);
    return Json.obj(
        "items",
        Json.array(list.subList(start, Math.min(list.size(), start + size))),
        "total",
        list.size(),
        "page",
        page,
        "size",
        size);
  }

  Object read(Access actor, String route, JSONObject query) throws Exception {
    if (route.equals("/v4/market-comparisons"))
      return new NativeExperience(store).comparisons(actor, query);
    if (route.equals("/v4/market-prices")) return new NativeExperience(store).market(actor, query);
    if (route.equals("/v4/accounts")) return new NativeExperience(store).accounts(actor, query);
    String[] s = route.substring(1).split("/");
    String resource = s[0], id = s.length > 1 ? s[1] : null, action = s.length > 2 ? s[2] : "";
    if (route.equals("/me")) return actor.user;
    if (resource.equals("guidance")) return history(actor, s[2], "guidance");
    if (route.equals("/me/ai-settings") || route.equals("/ai/availability"))
      return care.status(actor);
    if (route.equals("/workspace"))
      return Json.obj(
          "canManageOwnedProducts",
          !actor.role.equals("SYSTEM_ADMIN") && !actor.role.equals("WAREHOUSE_STAFF"),
          "warehouses",
          Json.array(actor.warehouses(true)),
          "ownedWarehouses",
          Json.array(actor.warehouses(true)),
          "assignedWarehouses",
          Json.array(actor.warehouses(false)),
          "role",
          actor.role);
    if (route.equals("/lookups")
        || route.equals("/workspace/lookups")
        || route.equals("/workspace/lookup")) return reports.lookup(actor, query);
    if (route.equals("/owned-warehouses")) return Json.array(actor.warehouses(true));
    if (route.equals("/owned-storage-units")) {
      List<JSONObject> list = new ArrayList<>();
      for (var row : store.all("storage-units"))
        if (store.assigned(row.optString("warehouseId"), actor.id, true))
          list.add(reports.enrich(row));
      return Json.array(list);
    }
    if (route.equals("/owned-products/summary")) return reports.productSummary(actor);
    if (route.equals("/financial-summary"))
      return reports.financial(
          actor, query.optString("warehouseId", null), actor.role.equals("SYSTEM_ADMIN"));
    if (route.equals("/sales-summary")) return reports.salesSummary(actor);
    if (route.equals("/market-analysis")) return market.analysis(query);
    if (route.equals("/inventory/summary")) {
      BigDecimal quantity = BigDecimal.ZERO;
      int count = 0;
      for (var row : reports.visible(actor, "batches", query)) {
        quantity = quantity.add(Json.kg(row));
        count++;
      }
      return new JSONArray()
          .put(Json.obj("quantityKg", Json.string(quantity), "batchCount", count));
    }
    if (resource.equals("users")) {
      actor.marketAdmin();
      if (id != null) {
        var person = store.user(id);
        actor.manageUser(person.optString("role"));
        return person;
      }
      List<JSONObject> users = new ArrayList<>();
      try (Cursor cursor = store.getReadableDatabase().rawQuery("SELECT data FROM users", null)) {
        while (cursor.moveToNext()) {
          var user = new JSONObject(cursor.getString(0));
          if (actor.role.equals("MARKET_ADMIN")
              && !user.optString("role").equals("MARKET_REPRESENTATIVE")) continue;
          if ((!query.has("role") || query.getString("role").equals(user.optString("role")))
              && (!query.has("status")
                  || query.getString("status").equals(user.optString("status")))) users.add(user);
        }
      }
      return page(users, query);
    }
    if (resource.equals("notifications") && "unread-count".equals(id)) {
      long count =
          reports.visible(actor, "notifications", new JSONObject()).stream()
              .filter(row -> !Json.flag(row, "read") && !Json.flag(row, "is_read"))
              .count();
      return Json.obj("count", count, "unreadCount", count);
    }
    if (resource.equals("owned-products")) {
      if (id == null) return Json.array(reports.visible(actor, "owned", query));
      if (action.isEmpty()) return owned.detail(actor, id);
      if (action.equals("product-care")) return history(actor, id, "guidance");
    }
    if (resource.equals("personal-storage-locations")) {
      if (id != null) return actor.own(id);
      return Json.array(reports.visible(actor, "locations", query));
    }
    if (resource.equals("warehouses") && action.equals("business-summary"))
      return reports.business(actor, id);
    if (resource.equals("warehouses") && action.equals("storage-units")) {
      query.put("warehouseId", id);
      return page(reports.visible(actor, "storage-units", query), query);
    }
    if (resource.equals("warehouses") && action.equals("assignments")) {
      actor.admin();
      JSONArray assigned = new JSONArray();
      try (var cursor =
          store
              .getReadableDatabase()
              .rawQuery("SELECT user_id FROM assignments WHERE warehouse=?", new String[] {id})) {
        while (cursor.moveToNext()) assigned.put(store.user(cursor.getString(0)));
      }
      return assigned;
    }
    if (resource.equals("storage-requests") && id != null) {
      var request = actor.require(id);
      if (action.equals("inspections")) return Json.array(warehouse.inspections(id));
      if (action.equals("history")) return history(actor, id, "request-events");
      if (action.equals("allocations")) return warehouse.allocations(actor, id);
    }
    if (resource.equals("storage-units") && id != null) {
      var unit = actor.require(id);
      if (action.equals("rates")) {
        if (s.length > 3) return domain.latestRate(id);
        List<JSONObject> rates = new ArrayList<>();
        for (var row : store.all("rates"))
          if (id.equals(row.optString("storageUnitId", row.optString("storage_unit_id"))))
            rates.add(row);
        return Json.array(rates);
      }
      if (action.equals("compatibility"))
        return Json.obj(
            "compatible",
            domain
                .unit(unit)
                .isCompatible(domain.product(store.get(query.getString("productId")))));
    }
    if (resource.equals("batches") && id != null) {
      var batch = actor.require(id);
      if (action.equals("movements")) return history(actor, id, "stock-movements");
      if (action.equals("quality-inspections")) return history(actor, id, "quality");
      if (action.equals("product-care")) return history(actor, id, "guidance");
      if (action.equals("charge-estimate"))
        return Json.obj("amountBdt", Json.string(domain.accrued(batch)), "asOf", LocalStore.now());
      if (action.equals("risk"))
        return Json.obj(
            "batchId",
            id,
            "saleBlocked",
            warehouse.saleBlocked(batch),
            "risk",
            warehouse.saleBlocked(batch) ? "REVIEW_REQUIRED" : "NORMAL",
            "reasons",
            new JSONArray(),
            "condition",
            warehouse.saleBlocked(batch) ? "AT_RISK" : "GOOD");
    }
    if (resource.equals("withdrawals") && action.equals("billing-preview")) {
      var row = actor.require(id);
      return Json.obj(
          "storageBdt", Json.string(domain.accrued(store.get(row.getString("batch_id")))));
    }
    if (route.equals("/billing-preview"))
      return Json.obj(
          "asOf",
          LocalStore.now(),
          "financialSummary",
          reports.financial(actor, query.optString("warehouseId", null), false));
    if (id != null && !action.isEmpty())
      throw new NativeFailure(
          501, "This operation is not available in the offline Android edition");
    if (id != null) return reports.enrich(actor.require(id));
    String mapped = kind(resource);
    if (!Set.of(
            "products",
            "product-categories",
            "warehouses",
            "storage-units",
            "storage-requests",
            "batches",
            "stock-movements",
            "invoices",
            "withdrawals",
            "releases",
            "sales",
            "markets",
            "observations",
            "forecasts",
            "notifications",
            "sale-intents",
            "recommendations")
        .contains(mapped)) throw new NativeFailure(404, "Unknown local resource");
    List<JSONObject> list = reports.visible(actor, mapped, query);
    if (Set.of(
            "products",
            "product-categories",
            "warehouses",
            "storage-units",
            "storage-requests",
            "batches",
            "notifications")
        .contains(mapped)) return page(list, query);
    return Json.array(list);
  }

  JSONArray history(Access actor, String parent, String kind) throws Exception {
    actor.require(parent);
    JSONArray array = new JSONArray();
    for (var row : store.all(kind))
      if (actor.canRead(row.getString("id"))
          && (parent.equals(row.optString("parentId"))
              || parent.equals(row.optString("batchId", row.optString("batch_id")))
              || parent.equals(row.optString("stock_id"))
              || parent.equals(row.optString("requestId", row.optString("request_id")))
              || parent.equals(row.optString("subjectId")))) array.put(reports.enrich(row));
    return array;
  }

  Object write(Access actor, String method, String route, JSONObject body, long version)
      throws Exception {
    if (route.startsWith("/v10/bookings")) return bookings.write(actor,route,body);
    if (route.equals("/v4/cost-preview")) return new NativeExperience(store).cost(body);
    if (route.equals("/v4/sale-review")) return new NativeExperience(store).review(actor, body);
    String[] s = route.substring(1).split("/");
    String resource = s[0], id = s.length > 1 ? s[1] : null, action = s.length > 2 ? s[2] : "";
    if (route.equals("/auth/password")) {
      auth.password(actor.user, body);
      return Json.obj("changed", true);
    }
    if (route.equals("/me")) {
      for (String key : List.of("displayName", "phone", "address"))
        if (body.has(key)) actor.user.put(key, body.get(key));
      Json.text(actor.user, "displayName");
      auth.update(actor.user);
      return actor.user;
    }
    if (resource.equals("users")) {
      actor.marketAdmin();
      if (id == null) {
        String role = Json.text(body, "role");
        if (!Set.of(
                "SYSTEM_ADMIN",
                "WAREHOUSE_MANAGER",
                "WAREHOUSE_STAFF",
                "MARKET_REPRESENTATIVE",
                "MARKET_ADMIN")
            .contains(role)) throw new NativeFailure(400, "Invalid staff role");
        actor.manageUser(role);
        return auth.create(body, role, "ACTIVE");
      }
      var user = store.user(id);
      actor.manageUser(user.optString("role"));
      if (action.equals("status")) {
        if (actor.id.equals(id))
          throw new NativeFailure(409, "Cannot suspend your own administrator account");
        String status = Json.text(body, "status");
        if (!Set.of("ACTIVE", "SUSPENDED").contains(status))
          throw new NativeFailure(400, "Invalid status");
        user.put("status", status)
            .put("authenticationVersion", user.optLong("authenticationVersion") + 1);
        store.getWritableDatabase().delete("sessions", "user_id=?", new String[] {id});
      } else
        for (String key : List.of("displayName", "phone", "address"))
          if (body.has(key)) user.put(key, body.get(key));
      auth.update(user);
      return user;
    }
    if (resource.equals("personal-storage-locations")) return owned.location(actor, id, body);
    if (resource.equals("owned-products")) {
      if (id == null) return owned.register(actor, body);
      return switch (action) {
        case "conditions" -> owned.condition(actor, id, body);
        case "expenses" -> owned.expense(actor, id, body);
        case "cost-completeness" -> owned.attest(actor, id, body);
        case "sales" -> owned.sell(actor, id, body);
        case "profit-projection" -> market.projection(actor, id, body, true);
        case "market-comparison" -> market.marketCompare(actor, id, body);
        default -> throw new NativeFailure(501, "Unknown personal product operation");
      };
    }
    if (route.equals("/storage-comparison")) return market.storageCompare(actor, body);
    if (resource.equals("warehouses") && action.equals("ownership")) {
      actor.admin();
      String owner = Json.text(body, "ownerId");
      var person = store.user(owner);
      if (!person.getString("role").equals("WAREHOUSE_MANAGER"))
        throw new NativeFailure(400, "Warehouse owner must be a manager");
      store
          .getWritableDatabase()
          .execSQL("UPDATE assignments SET owned=0 WHERE warehouse=?", new Object[] {id});
      store
          .getWritableDatabase()
          .execSQL(
              "INSERT INTO assignments VALUES(?,?,1) ON CONFLICT(warehouse,user_id) DO UPDATE SET"
                  + " owned=1",
              new Object[] {id, owner});
      return Json.obj("warehouseId", id, "ownerId", owner);
    }
    if (resource.equals("warehouses") && action.equals("expenses")) {
      actor.ownerWarehouse(id);
      String date = Json.text(body, "spentOn");
      if (java.time.LocalDate.parse(date).isAfter(LocalStore.today()))
        throw new NativeFailure(400, "Expense date is in the future");
      BigDecimal amount = Json.money(body, "amountBdt");
      if (amount == null || amount.signum() <= 0)
        throw new NativeFailure(400, "Positive expense amount required");
      return store.save(
          "warehouse-expenses",
          Json.obj(
              "warehouse_id",
              id,
              "warehouseId",
              id,
              "category",
              Json.text(body, "category"),
              "amountBdt",
              Json.string(amount),
              "amount_paisa",
              Json.paisa(amount),
              "spent_on",
              date,
              "description",
              body.optString("description")),
          actor.id,
          id,
          id);
    }
    if (route.equals("/alerts/evaluate")) {
      JSONArray alerts = new JSONArray();
      for (var row : reports.visible(actor, "owned", new JSONObject())) {
        var detail = owned.detail(actor, row.getString("id"));
        if (!detail.optString("attention").equals("NO_REPORTED_ISSUE")
            && Json.kg(row).signum() > 0) {
          JSONObject notice =
              Json.obj(
                  "title",
                  "Review product condition",
                  "message",
                  detail.getString("product_name"),
                  "stockId",
                  row.getString("id"),
                  "createdAt",
                  LocalStore.now(),
                  "read",
                  false);
          boolean exists = false;
          for (var old : store.all("notifications"))
            if (actor.canRead(old.getString("id"))
                && row.getString("id").equals(old.optString("stockId"))
                && !Json.flag(old, "read")) exists = true;
          if (!exists)
            alerts.put(store.save("notifications", notice, actor.id, null, row.getString("id")));
        }
      }
      return alerts;
    }
    if (resource.equals("markets")) {
      actor.marketAdmin();
      JSONObject row = id == null ? new JSONObject() : store.get(id);
      for (String field : List.of("name", "district", "location", "active"))
        if (body.has(field)) row.put(field, body.get(field));
      Json.text(row, "name");
      if (!row.has("active")) row.put("active", true);
      if (id == null) return store.save("markets", row, null, null, null);
      store.update(row);
      return row;
    }
    if (resource.equals("market-prices")) {
      actor.marketAdmin();
      if (id != null && action.equals("retract")) {
        var row = store.get(id);
        Json.text(body, "reason");
        row.put("status", "RETRACTED").put("retractionReason", body.getString("reason"));
        store
            .getWritableDatabase()
            .execSQL(
                "UPDATE market_observations SET"
                    + " status='RETRACTED',retracted_by=?,retracted_at=?,retraction_reason=? WHERE"
                    + " id=? AND status='ACTIVE'",
                new Object[] {actor.id, LocalStore.now(), body.getString("reason"), id});
        android.content.ContentValues retained = new android.content.ContentValues();
        retained.put("data", row.toString());
        store.getWritableDatabase().update("entities", retained, "id=?", new String[] {id});
        return row;
      }
      if (id == null) {
        String product = Json.text(body, "productId"), mid = Json.text(body, "marketId");
        store.get(product);
        store.get(mid);
        String provenance = Json.text(body, "provenance"),
            type = Json.text(body, "priceType"),
            date = Json.text(body, "observedOn");
        if (!Set.of("ACTUAL", "SIMULATED").contains(provenance)
            || !Set.of("WHOLESALE", "RETAIL").contains(type)
            || java.time.LocalDate.parse(date).isAfter(LocalStore.today()))
          throw new NativeFailure(400, "Invalid observation metadata");
        BigDecimal price =
            Json.decimal(body, body.has("priceBdtPerKg") ? "priceBdtPerKg" : "priceBdt");
        if (provenance.equals("ACTUAL") && !body.optBoolean("verified"))
          throw new NativeFailure(400, "Actual observations require explicit source attestation");
        bd.edu.diu.stockpilot.util.Checks.rate(price);
        if (price.signum() <= 0) throw new NativeFailure(400, "Positive observed price required");
        for (var row : store.all("observations"))
          if (product.equals(row.optString("product_id"))
              && mid.equals(row.optString("market_id"))
              && date.equals(row.optString("observed_on"))
              && type.equals(row.optString("price_type"))
              && provenance.equals(row.optString("provenance"))
              && !row.optString("status").equals("RETRACTED"))
            throw new NativeFailure(409, "Observation already exists");
        return store.save(
            "observations",
            Json.obj(
                "product_id",
                product,
                "productId",
                product,
                "market_id",
                mid,
                "marketId",
                mid,
                "price_type",
                type,
                "priceType",
                type,
                "provenance",
                provenance,
                "observed_on",
                date,
                "observedOn",
                date,
                "priceBdtPerKg",
                Json.string(price),
                "status",
                "ACTIVE",
                "verified",
                body.optBoolean("verified"),
                "sourceReference",
                body.optString("sourceReference"),
                "source",
                Json.text(body, "source"),
                "currency",
                "BDT",
                "unit",
                "KG"),
            null,
            null,
            null);
      }
    }

    if (resource.equals("storage-requests")) {
      if (id == null) return warehouse.submit(actor, body);
      return switch (action) {
        case "inspections" -> warehouse.inspect(actor, id, body);
        case "decision" -> warehouse.decision(actor, id, body);
        case "cancel" -> warehouse.cancel(actor, id, body);
        default -> throw new NativeFailure(400, "Unknown request transition");
      };
    }
    if (route.equals("/deposits")) return warehouse.deposit(actor, body);
    if (resource.equals("batches")) {
      return switch (action) {
        case "quality-inspections" -> warehouse.quality(actor, id, body);
        case "profit-projection" -> market.projection(actor, id, body, false);
        case "recommendations" -> market.recommend(actor, id, body);
        case "monitoring-check" -> {
          var batch = actor.require(id);
          actor.operator(batch.getString("warehouseId"));
          yield Json.obj(
              "saleBlocked", warehouse.saleBlocked(batch), "checkedAt", LocalStore.now());
        }
        default -> throw new NativeFailure(400, "Unknown batch operation");
      };
    }
    if (resource.equals("withdrawals")) {
      if (id == null) return warehouse.withdrawal(actor, body);
      if (action.equals("release")) return warehouse.release(actor, id, body, version);
      if (Set.of("approve", "reject", "cancel").contains(action))
        return warehouse.withdrawalDecision(actor, id, action);
    }

    if (resource.equals("withdrawals") && action.equals("sale-intents")) {
      var withdrawal = actor.own(id);
      if (!withdrawal.optString("status").equals("APPROVED"))
        throw new NativeFailure(409, "Approved withdrawal required");
      for (var intent : store.all("sale-intents"))
        if (id.equals(intent.optString("withdrawal_id"))
            && intent.optString("status").equals("PENDING"))
          throw new NativeFailure(409, "A pending intent already exists");
      for (String field : List.of("revenueBdt", "transportBdt", "otherCostBdt"))
        if (Json.money(body, field) == null)
          throw new NativeFailure(400, "Explicit sale terms required");
      return store.save(
          "sale-intents",
          Json.obj(
              "withdrawal_id",
              id,
              "status",
              "PENDING",
              "revenueBdt",
              body.getString("revenueBdt"),
              "transportBdt",
              body.getString("transportBdt"),
              "otherCostBdt",
              body.getString("otherCostBdt"),
              "buyerReference",
              Json.text(body, "buyerReference"),
              "createdAt",
              LocalStore.now()),
          actor.id,
          store.get(withdrawal.getString("batch_id")).getString("warehouseId"),
          id);
    }
    if (resource.equals("sale-intents") && action.equals("cancel")) {
      var intent = actor.own(id);
      if (!intent.optString("status").equals("PENDING"))
        throw new NativeFailure(409, "Only pending intent may be cancelled");
      intent.put("status", "CANCELLED");
      store.update(intent);
      return intent;
    }
    if (resource.equals("withdrawals") && action.equals("direct-sale")) {
      var withdrawal = actor.require(id);
      var batch = store.get(withdrawal.getString("batch_id"));
      actor.operator(batch.getString("warehouseId"));
      JSONObject intent = null;
      for (var candidate : store.all("sale-intents"))
        if (id.equals(candidate.optString("withdrawal_id"))
            && candidate.optString("status").equals("PENDING")) {
          intent = candidate;
          break;
        }
      if (intent == null)
        throw new NativeFailure(409, "Owner-confirmed pending sale intent required");
      var owner = store.user(batch.getString("ownerId"));
      if (!owner.optString("status").equals("ACTIVE"))
        throw new NativeFailure(409, "Customer account is inactive");
      var release = warehouse.release(actor, id, body, version);
      JSONObject terms = new JSONObject(intent.toString());
      terms
          .put("releaseId", release.getString("id"))
          .put("quantityKg", release.getString("quantityKg"));
      var sale = warehouse.sellRelease(new Access(store, owner), terms);
      intent.put("status", "EXECUTED");
      store.update(intent);
      return Json.obj(
          "releaseId",
          release.getString("id"),
          "saleId",
          sale.getString("id"),
          "status",
          "EXECUTED");
    }
    if (route.equals("/sales")) return warehouse.sellRelease(actor, body);

    if (resource.equals("invoices") && id == null) {
      String wid = Json.text(body, "warehouseId"), owner = Json.text(body, "ownerId");
      actor.manager(wid);
      if (!store.user(owner).optString("status").equals("ACTIVE"))
        throw new NativeFailure(400, "Active customer required");
      boolean associated = false;
      for (var request : store.all("storage-requests"))
        if (wid.equals(request.optString("warehouseId"))
            && owner.equals(request.optString("ownerId"))) associated = true;
      if (!associated) Access.deny();
      return store.save(
          "invoices",
          Json.obj(
              "ownerId",
              owner,
              "owner_id",
              owner,
              "warehouseId",
              wid,
              "warehouse_id",
              wid,
              "status",
              "DRAFT",
              "createdAt",
              LocalStore.now(),
              "currency",
              "BDT"),
          owner,
          wid,
          null);
    }
    if (resource.equals("invoices") && (action.equals("items") || action.equals("issue"))) {
      var invoice = actor.require(id);
      actor.manager(invoice.getString("warehouseId"));
      if (!invoice.optString("status").equals("DRAFT"))
        throw new NativeFailure(409, "Issued invoices are immutable");
      if (action.equals("issue")) {
        if (reports.enrich(invoice).getJSONArray("items").length() == 0)
          throw new NativeFailure(409, "Empty invoice cannot be issued");
        invoice.put("status", "ISSUED").put("issuedAt", LocalStore.now());
        store.update(invoice);
        return invoice;
      }
      BigDecimal amount = Json.money(body, "handlingAmountBdt");
      if (amount == null || amount.signum() <= 0)
        throw new NativeFailure(400, "Positive approved handling amount required");
      return store.save(
          "invoice-items",
          Json.obj(
              "invoiceId",
              id,
              "kind",
              "HANDLING",
              "description",
              Json.text(body, "description"),
              "amountBdt",
              Json.string(amount),
              "amount_paisa",
              Json.paisa(amount)),
          invoice.getString("ownerId"),
          invoice.getString("warehouseId"),
          id);
    }
    if (resource.equals("invoices") && action.equals("payments"))
      return warehouse.pay(actor, id, body);
    if (route.equals("/billing-runs")) {
      String wid = Json.text(body, "warehouseId");
      actor.manager(wid);
      java.time.Instant cutoff =
          java.time.Instant.parse(body.optString("cutoff", LocalStore.now()))
              .truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
      if (cutoff.isAfter(java.time.Instant.now()))
        throw new NativeFailure(400, "Billing cutoff cannot be in the future");
      JSONArray charged = new JSONArray();
      for (var batch : store.all("batches"))
        if (wid.equals(batch.optString("warehouseId")) && Json.kg(batch).signum() > 0) {
          java.time.Instant start = java.time.Instant.parse(batch.getString("billedUntil"));
          if (cutoff.isBefore(start)) continue;
          BigDecimal charge = domain.charge(batch, Json.kg(batch), start, cutoff);
          if (charge.signum() > 0)
            warehouse.invoice(
                actor,
                wid,
                batch.getString("ownerId"),
                charge,
                "Elapsed storage segment",
                batch.getString("id"));
          batch
              .put(
                  "remainingStorageBdt",
                  Json.string(
                      new BigDecimal(batch.optString("remainingStorageBdt", "0.00")).add(charge)))
              .put("billedUntil", cutoff.toString());
          store.update(batch);
          charged.put(batch.getString("id"));
        }
      return Json.obj("batchIds", charged, "asOf", LocalStore.now());
    }
    if (route.equals("/forecasts")) return market.forecast(actor, body);
    if (route.equals("/forecast-evaluations")) return market.evaluate(body);
    if (resource.equals("notifications")) {
      if (id == null || id.equals("read-all")) {
        for (var row : reports.visible(actor, "notifications", new JSONObject())) {
          row.put("read", true).put("is_read", 1);
          store.update(row);
        }
        return Json.obj("read", true);
      }
      var row = actor.own(id);
      row.put("read", true).put("is_read", 1);
      store.update(row);
      return row;
    }
    if (Set.of("products", "product-categories", "warehouses", "storage-units").contains(resource))
      return catalog(actor, method, resource, id, action, s, body);
    throw new NativeFailure(
        501,
        "This operation is not available in the offline Android edition; existing data was"
            + " retained");
  }

  JSONObject catalog(
      Access actor,
      String method,
      String kind,
      String id,
      String action,
      String[] segments,
      JSONObject body)
      throws Exception {
    if (kind.equals("storage-units") && action.equals("rates")) {
      var unit = store.get(id);
      actor.manager(unit.getString("warehouseId"));
      JSONObject rate = new JSONObject(body.toString());
      rate.put("storage_unit_id", id)
          .put("storageUnitId", id)
          .put("effective_from", Json.text(body, "effectiveFrom"));
      if (java.time.Instant.parse(rate.getString("effective_from"))
          .isBefore(java.time.Instant.now().minusSeconds(60)))
        throw new NativeFailure(400, "Rates cannot be backdated");
      for (String field : List.of("base", "energy", "ventilation")) {
        String amount = field + "Rate";
        rate.put(
            field + "_micros_per_kg",
            bd.edu.diu.stockpilot.util.Checks.rate(new BigDecimal(body.optString(amount, "0")))
                .movePointRight(6)
                .longValueExact());
      }
      rate.put("period", Json.text(body, "period"));
      return store.save("rates", rate, null, unit.getString("warehouseId"), id);
    }
    actor.admin();
    if (kind.equals("warehouses") && action.equals("assignments")) {
      String user = segments.length > 3 ? segments[3] : Json.text(body, "userId");
      var person = store.user(user);
      if (!Set.of("WAREHOUSE_MANAGER", "WAREHOUSE_STAFF").contains(person.optString("role")))
        throw new NativeFailure(400, "Choose warehouse personnel");
      if (method.equals("DELETE"))
        store
            .getWritableDatabase()
            .delete("assignments", "warehouse=? AND user_id=?", new String[] {id, user});
      else
        store
            .getWritableDatabase()
            .execSQL("INSERT OR IGNORE INTO assignments VALUES(?,?,0)", new Object[] {id, user});
      return Json.obj("assigned", !method.equals("DELETE"));
    }
    JSONObject row = id == null ? new JSONObject() : store.get(id);
    if (id != null) {
      for (var entry : store.all("batches"))
        if (id.equals(entry.optString("productId"))
            || id.equals(entry.optString("storageUnitId"))
            || id.equals(entry.optString("unitId")))
          if (!action.equals("status"))
            throw new NativeFailure(409, "Referenced definitions are immutable");
    }
    if (id != null && !action.equals("status")) {
      for (var stock : store.all("owned")) {
        if (id.equals(stock.optString("unit_id")) || id.equals(stock.optString("product_id"))) {
          throw new NativeFailure(409, "Referenced own-stock definitions are immutable");
        }
      }
    }
    Set<String> allowed =
        switch (kind) {
          case "products" ->
              Set.of(
                  "name",
                  "categoryId",
                  "measurementUnit",
                  "description",
                  "minimumCelsius",
                  "maximumCelsius",
                  "requiresAirflow",
                  "allowedStorageTypes",
                  "shelfLifeDays",
                  "active");
          case "product-categories" -> Set.of("name", "description", "active");
          case "warehouses" -> Set.of("name", "location", "description", "operatorId", "active");
          default ->
              Set.of(
                  "warehouseId",
                  "code",
                  "storageType",
                  "capacityKg",
                  "minimumCelsius",
                  "maximumCelsius",
                  "hasAirflow",
                  "active");
        };
    for (String field : allowed) if (body.has(field)) row.put(field, body.get(field));
    if (!row.has("active")) row.put("active", true);
    if (!kind.equals("storage-units")) Json.text(row, "name");
    if (kind.equals("products")) {
      store.get(Json.text(row, "categoryId"));
      domain.product(withId(row));
    }
    if (kind.equals("storage-units")) {
      store.get(Json.text(row, "warehouseId"));
      domain.unit(withId(row));
      if (id != null
          && domain.occupied(id).compareTo(new BigDecimal(row.getString("capacityKg"))) > 0)
        throw new NativeFailure(409, "Capacity is below current occupancy");
    }
    if (id == null) {
      var created =
          store.save(
              kind,
              row,
              null,
              kind.equals("storage-units") ? row.getString("warehouseId") : null,
              null);
      if (kind.equals("warehouses")) {
        var operator = store.user(Json.text(body, "operatorId"));
        if (!operator.optString("role").equals("WAREHOUSE_MANAGER"))
          throw new NativeFailure(400, "Warehouse manager required");
        store
            .getWritableDatabase()
            .execSQL(
                "INSERT INTO assignments VALUES(?,?,0)",
                new Object[] {created.getString("id"), operator.getString("id")});
      }
      return created;
    }
    store.update(row);
    return row;
  }

  JSONObject withId(JSONObject row) throws Exception {
    JSONObject result = new JSONObject(row.toString());
    if (!result.has("id")) result.put("id", LocalStore.id());
    return result;
  }
}
