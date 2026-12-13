package com.almamun252.stockpilotai;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.*;
import bd.edu.diu.stockpilot.service.market.MarketDemoGenerator;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.function.Consumer;
import org.json.*;

/**
 * Incremental schema/data upgrade. Runs on the native bridge worker, inside SQLiteOpenHelper's
 * transaction.
 */
final class NativeMarketUpgrade {
  static void initialize(Context context, SQLiteDatabase db, Consumer<String> progress)
      throws Exception {
    progress.accept("MARKET_DATA");
    boolean exists;
    try (Cursor rows =
        db.rawQuery("SELECT 1 FROM sqlite_master WHERE name='market_observations'", null)) {
      exists = rows.moveToFirst();
    }
    if (!exists) {
      db.execSQL(
          "CREATE TABLE market_observations(id TEXT PRIMARY KEY,product_id TEXT NOT NULL REFERENCES"
              + " entities(id),market_id TEXT NOT NULL REFERENCES entities(id),price_type TEXT NOT"
              + " NULL,provenance TEXT NOT NULL,observed_on TEXT NOT NULL,price_micro_bdt INTEGER"
              + " NOT NULL CHECK(price_micro_bdt>0),unit TEXT NOT NULL,source TEXT NOT"
              + " NULL,source_reference TEXT NOT NULL,verified INTEGER NOT NULL,created_by TEXT NOT"
              + " NULL REFERENCES users(id),created_at TEXT NOT NULL,status TEXT NOT NULL DEFAULT"
              + " 'ACTIVE',retracted_by TEXT,retracted_at TEXT,retraction_reason TEXT)");
      db.execSQL(
          "CREATE UNIQUE INDEX ux_active_market_observation ON"
              + " market_observations(product_id,market_id,price_type,provenance,observed_on) WHERE"
              + " status='ACTIVE'");
      String ddl =
          new String(
              context.getAssets().open("market-v5.sql").readAllBytes(), StandardCharsets.UTF_8);
      for (String sql : ddl.split("(?m)^-- statement\s*$")) if (!sql.isBlank()) db.execSQL(sql);
    }
    // Only the app's explicit synthetic initializer marker permits dataset/account generation.
    try (Cursor marker =
        db.rawQuery("SELECT value FROM metadata WHERE name='initializedOn'", null)) {
      if (!marker.moveToFirst()) return;
    }
    try (Cursor marker = db.rawQuery("SELECT 1 FROM market_seed_versions WHERE version=5", null)) {
      if (marker.moveToFirst()) return;
    }
    String admin;
    try (Cursor rows =
        db.rawQuery("SELECT id FROM users WHERE email='admin@stockpilot.demo'", null)) {
      if (!rows.moveToFirst()) throw new IllegalStateException("Demo administrator missing");
      admin = rows.getString(0);
    }
    String at = LocalStore.now();
    JSONObject config =
        new JSONObject(
            new String(
                context.getAssets().open("market-v5-catalog.json").readAllBytes(),
                StandardCharsets.UTF_8));
    Map<String, String> categories = new LinkedHashMap<>();
    for (int i = 0; i < config.getJSONArray("categories").length(); i++) {
      JSONObject definition = config.getJSONArray("categories").getJSONObject(i);
      String name = definition.getString("nameEn"), id = find(db, "product-categories", name);
      if (id == null) {
        id = MarketDemoGenerator.id("category:" + name);
        save(
            db,
            "product-categories",
            Json.obj(
                "id",
                id,
                "name",
                name,
                "description",
                "Synthetic university dataset",
                "active",
                true),
            null);
      }
      categories.put(name, id);
      localize(db, "product-categories", id, definition);
    }
    List<JSONObject> products = new ArrayList<>();
    for (int i = 0; i < config.getJSONArray("products").length(); i++) {
      JSONObject definition = config.getJSONArray("products").getJSONObject(i);
      String name = definition.getString("nameEn"),
          id = find(db, "products", name),
          category = definition.getString("category");
      if (id == null) {
        id = MarketDemoGenerator.id("product:" + name);
        boolean fresh = Set.of("Vegetables", "Fruit", "Roots and tubers").contains(category);
        save(
            db,
            "products",
            Json.obj(
                "id",
                id,
                "name",
                name,
                "categoryId",
                categories.get(category),
                "measurementUnit",
                "KG",
                "shelfLifeDays",
                fresh ? 14 : 180,
                "minimumCelsius",
                fresh ? "0" : "10",
                "maximumCelsius",
                fresh ? "15" : "30",
                "requiresAirflow",
                !fresh,
                "allowedStorageTypes",
                fresh
                    ? new JSONArray(List.of("REFRIGERATED"))
                    : new JSONArray(List.of("GENERAL", "VENTILATED")),
                "description",
                "SYNTHETIC illustrative configuration; not agricultural safety guidance",
                "active",
                true),
            null);
      }
      localize(db, "products", id, definition);
      definition.put("id", id);
      products.add(definition);
      db.execSQL(
          "INSERT OR IGNORE INTO market_seed_members VALUES('products',?,?)",
          new Object[] {id, name});
    }
    List<String> markets = new ArrayList<>();
    Map<String, String> regions = new HashMap<>();
    for (int i = 0; i < config.getJSONArray("markets").length(); i++) {
      JSONObject definition = config.getJSONArray("markets").getJSONObject(i);
      String name = definition.getString("nameEn"), id = find(db, "markets", name);
      regions.put(
          definition.getString("regionEn").toLowerCase(java.util.Locale.ROOT),
          definition.getString("regionBn"));
      if (id == null) {
        id = MarketDemoGenerator.id("market:" + name);
        save(
            db,
            "markets",
            Json.obj(
                "id",
                id,
                "name",
                name,
                "location",
                "Public market name; no participation implied",
                "district",
                definition.getString("regionEn"),
                "active",
                true),
            null);
      }
      localize(db, "markets", id, definition);
      markets.add(id);
      db.execSQL(
          "INSERT OR IGNORE INTO market_seed_members VALUES('markets',?,?)",
          new Object[] {id, name});
    }
    try (Cursor rows = db.rawQuery("SELECT id,data FROM entities WHERE kind='markets'", null)) {
      while (rows.moveToNext()) {
        JSONObject old = new JSONObject(rows.getString(1));
        String id = rows.getString(0);
        if (old.optString("location").equalsIgnoreCase("Synthetic demonstration location")) {
          if (!markets.contains(id)) markets.add(id);
          String region = old.optString("district");
          localize(
              db,
              "markets",
              id,
              Json.obj(
                  "nameEn",
                  old.getString("name"),
                  "nameBn",
                  regions.get(region.toLowerCase(java.util.Locale.ROOT)) + " বাজার",
                  "regionEn",
                  region,
                  "regionBn",
                  regions.get(region.toLowerCase(java.util.Locale.ROOT))));
          db.execSQL(
              "INSERT OR IGNORE INTO market_seed_members VALUES('markets',?,?)",
              new Object[] {id, "legacy:" + id});
        }
      }
    }
    String representative;
    try (Cursor rows =
        db.rawQuery("SELECT id,data FROM users WHERE email='market@stockpilot.demo'", null)) {
      if (rows.moveToFirst()) {
        representative = rows.getString(0);
        if (!new JSONObject(rows.getString(1)).getString("role").equals("MARKET_REPRESENTATIVE"))
          throw new IllegalStateException("Existing demo email collision; account retained");
      } else {
        representative = MarketDemoGenerator.id("representative");
        JSONObject user =
            Json.obj(
                "id",
                representative,
                "email",
                "market@stockpilot.demo",
                "displayName",
                "Nusrat Jahan",
                "role",
                "MARKET_REPRESENTATIVE",
                "status",
                "ACTIVE",
                "authenticationVersion",
                0);
        db.execSQL(
            "INSERT INTO users(id,email,password_hash,data,revision) VALUES(?,?,?,?,0)",
            new Object[] {
              representative, "market@stockpilot.demo", Passwords.hash("Demo@123"), user.toString()
            });
      }
    }
    for (int i = 0; i < 2; i++)
      db.execSQL(
          "INSERT OR IGNORE INTO market_assignments VALUES(?,?,?,?,1)",
          new Object[] {representative, markets.get(i), admin, at});
    // Preserve and index all pre-V5 observations, including manually entered/retracted records.
    try (Cursor rows = db.rawQuery("SELECT data FROM entities WHERE kind='observations'", null)) {
      while (rows.moveToNext()) {
        JSONObject row = new JSONObject(rows.getString(0));
        long micro =
            row.has("price_micro_bdt")
                ? row.getLong("price_micro_bdt")
                : new java.math.BigDecimal(row.getString("priceBdtPerKg"))
                    .movePointRight(6)
                    .longValueExact();
        db.execSQL(
            "INSERT OR IGNORE INTO"
                + " market_observations(id,product_id,market_id,price_type,provenance,observed_on,price_micro_bdt,unit,source,source_reference,verified,created_by,created_at,status)"
                + " VALUES(?,?,?,?,?,?,?,'KG',?,?,?,?,?,?)",
            new Object[] {
              row.getString("id"),
              row.optString("product_id", row.optString("productId")),
              row.optString("market_id", row.optString("marketId")),
              row.optString("price_type", row.optString("priceType")),
              row.getString("provenance"),
              row.optString("observed_on", row.optString("observedOn")),
              micro,
              row.optString("source", "Retained observation"),
              row.optString(
                  "source_reference", row.optString("sourceReference", "Retained pre-V5 evidence")),
              Json.flag(row, "verified") ? 1 : 0,
              row.optString("created_by", admin),
              row.optString("created_at", at),
              row.optString("status", "ACTIVE")
            });
        if ("RETRACTED".equals(row.optString("status")))
          db.execSQL(
              "UPDATE market_observations SET retracted_by=?,retracted_at=?,retraction_reason=?"
                  + " WHERE id=?",
              new Object[] {
                Json.nullable(row, "retracted_by"),
                Json.nullable(row, "retracted_at"),
                row.optString(
                    "retraction_reason", row.optString("retractionReason", "Retained retraction")),
                row.getString("id")
              });
      }
    }
    LocalDate end = LocalStore.today(), start = end.minusDays(179);
    SQLiteStatement insert =
        db.compileStatement(
            "INSERT OR IGNORE INTO"
                + " market_observations(id,product_id,market_id,price_type,provenance,observed_on,price_micro_bdt,unit,source,source_reference,verified,created_by,created_at,status)"
                + " VALUES(?,?,?,?,'SIMULATED',?,?,'KG','SYNTHETIC UNIVERSITY DEMO V5','Invented"
                + " deterministic prices; not live market data',0,?,?,'ACTIVE')");
    long begun = System.nanoTime();
    try {
      for (int m = 0; m < markets.size(); m++)
        for (int p = 0; p < products.size(); p++)
          for (int day = 0; day < 180; day++)
            for (String type : List.of("WHOLESALE", "RETAIL")) {
              String product = products.get(p).getString("id"),
                  market = markets.get(m),
                  date = start.plusDays(day).toString();
              insert.clearBindings();
              insert.bindString(1, MarketDemoGenerator.id(product + market + type + date));
              insert.bindString(2, product);
              insert.bindString(3, market);
              insert.bindString(4, type);
              insert.bindString(5, date);
              insert.bindLong(
                  6,
                  MarketDemoGenerator.priceMicro(
                      products.get(p).getLong("basePaisa"), p, m, day, type.equals("RETAIL")));
              insert.bindString(7, admin);
              insert.bindString(8, at);
              insert.executeInsert();
            }
    } finally {
      insert.close();
    }
    long count;
    try (Cursor rows =
        db.rawQuery(
            "SELECT COUNT(*) FROM market_observations WHERE provenance='SIMULATED' AND observed_on"
                + " BETWEEN ? AND ?",
            new String[] {start.toString(), end.toString()})) {
      rows.moveToFirst();
      count = rows.getLong(0);
    }
    db.execSQL(
        "INSERT INTO market_seed_versions VALUES(5,?,?,?,?)",
        new Object[] {at, start.toString(), end.toString(), count});
    db.execSQL(
        "INSERT INTO metadata(name,value) VALUES('marketV5Millis',?) ON CONFLICT(name) DO UPDATE"
            + " SET value=excluded.value",
        new Object[] {String.valueOf((System.nanoTime() - begun) / 1000000)});
  }

  private static String find(SQLiteDatabase db, String kind, String name) throws Exception {
    try (Cursor rows =
        db.rawQuery("SELECT id,data FROM entities WHERE kind=?", new String[] {kind})) {
      while (rows.moveToNext())
        if (new JSONObject(rows.getString(1)).optString("name").equalsIgnoreCase(name))
          return rows.getString(0);
    }
    return null;
  }

  private static void save(SQLiteDatabase db, String kind, JSONObject data, String parent)
      throws Exception {
    db.execSQL(
        "INSERT INTO entities(id,kind,parent,data) VALUES(?,?,?,?)",
        new Object[] {data.getString("id"), kind, parent, data.toString()});
  }

  private static void localize(SQLiteDatabase db, String kind, String id, JSONObject labels)
      throws Exception {
    try (Cursor current = db.rawQuery("SELECT data FROM entities WHERE id=?", new String[] {id})) {
      if (current.moveToFirst()) {
        JSONObject row = new JSONObject(current.getString(0));
        String description = row.optString("description", "").toLowerCase(java.util.Locale.ROOT);
        if (!description.contains("synthetic")
            && !row.optString("location").equalsIgnoreCase("Synthetic demonstration location")
            && !row.optString("location").equals("Public market name; no participation implied"))
          return;
      }
    }
    db.execSQL(
        "INSERT OR IGNORE INTO"
            + " catalog_localizations(kind,record_id,name_en,name_bn,region_en,region_bn,active)"
            + " VALUES(?,?,?,?,?,?,1)",
        new Object[] {
          kind,
          id,
          labels.getString("nameEn"),
          Json.nullable(labels, "nameBn"),
          Json.nullable(labels, "regionEn"),
          Json.nullable(labels, "regionBn")
        });
  }
}
