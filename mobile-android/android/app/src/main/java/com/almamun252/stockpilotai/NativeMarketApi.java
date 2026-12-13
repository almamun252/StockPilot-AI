package com.almamun252.stockpilotai;

import bd.edu.diu.stockpilot.service.market.*;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.*;
import org.json.*;

/** Routes shared reporting rules to private on-device SQLite; no network authority. */
final class NativeMarketApi {
  private final LocalApi api;
  private final NativeMarketReportingRepository repository;
  private final MarketPriceReportingService service;

  NativeMarketApi(LocalApi api) throws Exception {
    this.api = api;
    repository = new NativeMarketReportingRepository(api.store);
    service =
        new MarketPriceReportingService(
            repository,
            Clock.systemUTC(),
            true,
            new BigDecimal(api.store.marketAnomalyThreshold()));
  }

  Object request(
      Access actor, String method, String route, JSONObject query, JSONObject body, String key)
      throws Exception {
    try {
      String[] parts = route.substring(1).split("/");
      if (method.equals("GET")) {
        if (parts[1].equals("previous"))
          return new JSONArray(
              service.previousPrices(
                  actor.id, query.getString("marketId"), query.getString("observedOn")));
        if (parts[1].equals("report-page"))
          return new JSONArray(service.reportPage(actor.id, query.optInt("page", 0)));
        if (parts[1].equals("reporting")) return new JSONObject(service.dashboard(actor.id));
        if (parts[1].equals("report-detail"))
          return new JSONObject(service.reportDetail(actor.id, parts[2]));
        if (parts[1].equals("history")) return new JSONArray(service.history(actor.id, parts[2]));
        if (parts[1].equals("catalog")) {
          var rows = repository.catalog(parts[2]);
          if (parts.length > 3) {
            for (var row : rows) if (parts[3].equals(row.get("id"))) return new JSONObject(row);
            throw new NativeFailure(404, "Catalog unavailable");
          }
          List<Map<String, Object>> filtered = new ArrayList<>();
          String search = query.optString("q", "").toLowerCase(Locale.ROOT);
          for (var row : rows)
            if ((row.get("id")
                    + " "
                    + row.get("nameEn")
                    + " "
                    + row.get("nameBn")
                    + " "
                    + row.get("regionEn")
                    + " "
                    + row.get("regionBn"))
                .toLowerCase(Locale.ROOT)
                .contains(search)) filtered.add(row);
          int page = query.optInt("page", 0), size = query.optInt("size", 100);
          if (page < 0 || size < 1 || size > 100) throw new NativeFailure(400, "Invalid page");
          int start = (int) Math.min(filtered.size(), (long) page * size);
          return Json.obj(
              "items",
              new JSONArray(filtered.subList(start, Math.min(filtered.size(), start + size))),
              "total",
              filtered.size(),
              "page",
              page,
              "size",
              size);
        }
      } else if (method.equals("POST") || method.equals("PUT")) {
        var input = Json.map(body);
        if (parts[1].equals("reports")) {
          if (parts[2].equals("preview")) return new JSONObject(service.preview(actor.id, input));
          if (parts[2].equals("discard") && parts.length == 4)
            return new JSONObject(service.discardDraft(actor.id, parts[3]));
          if (!Set.of("publish", "draft").contains(parts[2]))
            throw new NativeFailure(400, "Unknown reporting action");
          return new JSONObject(service.submit(actor.id, input, key, parts[2].equals("publish")));
        }
        if (parts[1].equals("assignments"))
          return new JSONObject(service.assign(actor.id, input, key));
        if (parts[1].equals("review"))
          return new JSONObject(service.review(actor.id, parts[2], input, key));
        if (parts[1].equals("catalog")) {
          actor.marketAdmin();
          if (key == null || key.length() < 8 || key.length() > 128)
            throw new NativeFailure(400, "Mutation key required");
          var db = api.store.getWritableDatabase();
          db.beginTransaction();
          try {
            String kind = parts[2], id = parts.length > 3 ? parts[3] : null;
            if (actor.role.equals("MARKET_ADMIN") && !kind.equals("markets"))
              throw new NativeFailure(
                  403, "System administrator required for product catalog changes");
            String fingerprint = method + route + body.toString();
            var receipt = repository.receipt(actor.id, key);
            if (!receipt.isEmpty()) {
              if (!fingerprint.equals(receipt.get("fingerprint")))
                throw new NativeFailure(409, "Mutation key has different catalog input");
              return new JSONObject((Map<?, ?>) receipt.get("result"));
            }

            String english = body.optString("nameEn", body.optString("name")).strip(),
                bangla = body.optString("nameBn", "").strip();
            if (english.isEmpty() || english.length() > 254 || bangla.length() > 254)
              throw new NativeFailure(400, "English name required; maximum 254 characters");
            JSONObject core = new JSONObject(body.toString());
            core.put("name", english);
            JSONObject result;
            if (id != null && (kind.equals("markets") || body.optBoolean("metadataOnly"))) {
              result = api.store.get(id);
              if (!kind.equals("markets") && body.has("active"))
                result =
                    api.catalog(
                        actor,
                        method,
                        kind,
                        id,
                        "status",
                        new String[] {kind},
                        Json.obj("active", body.getBoolean("active")));
            } else if (kind.equals("markets"))
              result = (JSONObject) api.write(actor, method, "/markets", core, -1);
            else result = api.catalog(actor, method, kind, id, "", new String[] {kind}, core);
            id = result.getString("id");
            input.put("nameEn", english);
            input.put("nameBn", bangla.isBlank() ? null : bangla);
            repository.localize(kind, id, input);
            repository.event(
                id, actor.id, "CATALOG_LOCALIZED", LocalStore.now(), Map.of("kind", kind));
            repository.receipt(actor.id, key, fingerprint, Json.map(result));
            db.setTransactionSuccessful();
            return result;
          } finally {
            db.endTransaction();
          }
        }
      }
      throw new NativeFailure(404, "Unknown market operation");
    } catch (MarketReportingException e) {
      throw new NativeFailure(e.getStatus(), e.getMessage());
    }
  }
}
