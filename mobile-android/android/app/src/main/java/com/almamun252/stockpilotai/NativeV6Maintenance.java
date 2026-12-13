package com.almamun252.stockpilotai;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import bd.edu.diu.stockpilot.service.demo.SeedCleanupPlanner;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import org.json.*;

/**
 * A backed-up, transactional upgrade using immutable fixture IDs and full original-value matching.
 */
final class NativeV6Maintenance {
  private static final Set<String> ACTIVITY =
      Set.of(
          "storage-requests",
          "inspections",
          "batches",
          "quality",
          "stock-movements",
          "request-events",
          "locations",
          "owned",
          "conditions",
          "product-expenses",
          "personal-sales",
          "owned-movements",
          "warehouse-expenses",
          "invoices",
          "invoice-items",
          "payments",
          "withdrawals",
          "releases",
          "sales",
          "notifications",
          "forecasts",
          "projections",
          "guidance",
          "recommendations");

  static String backup(Context context, SQLiteDatabase db) {
    File directory = new File(context.getFilesDir(), "recovery");
    if (!directory.isDirectory() && !directory.mkdirs())
      throw new IllegalStateException("Recovery directory unavailable; upgrade stopped");
    File file = new File(directory, "before-v6-" + UUID.randomUUID() + ".sqlite3");
    db.execSQL("VACUUM INTO ?", new Object[] {file.getAbsolutePath().replace('\\', '/')});
    if (!file.isFile() || file.length() == 0)
      throw new IllegalStateException("Recovery backup failed; upgrade stopped");
    return file.getAbsolutePath();
  }

  static void initialize(Context context, SQLiteDatabase db, String backup) throws Exception {
    db.execSQL(
        "CREATE TABLE IF NOT EXISTS local_maintenance_runs(version INTEGER PRIMARY KEY,applied_at"
            + " TEXT NOT NULL,backup_path TEXT NOT NULL,removed_json TEXT NOT NULL,retained_json"
            + " TEXT NOT NULL,operation_origin TEXT NOT NULL)");
    try (Cursor rows = db.rawQuery("SELECT 1 FROM local_maintenance_runs WHERE version=6", null)) {
      if (rows.moveToFirst()) return;
    }
    String initialized;
    try (Cursor rows = db.rawQuery("SELECT value FROM metadata WHERE name='initializedOn'", null)) {
      if (!rows.moveToFirst()) throw new IllegalStateException("Recognized demo marker required");
      initialized = rows.getString(0);
    }
    JSONObject fixture =
        new JSONObject(
            new String(
                context.getAssets().open("stockpilot-demo.json").readAllBytes(),
                StandardCharsets.UTF_8));
    long days =
        java.time.temporal.ChronoUnit.DAYS.between(
            LocalDate.parse(fixture.getString("initializedOn")), LocalDate.parse(initialized));
    fixture = (JSONObject) LocalStore.shift(fixture, days);
    Map<String, Map<String, Object>> originals = new HashMap<>();
    JSONArray entities = fixture.getJSONArray("entities");
    for (int i = 0; i < entities.length(); i++) {
      JSONObject row = entities.getJSONObject(i);
      if (ACTIVITY.contains(row.getString("kind")))
        originals.put(row.getString("id"), Json.map(row));
    }
    List<SeedCleanupPlanner.Record> records = new ArrayList<>();
    try (Cursor rows =
        db.rawQuery("SELECT id,kind,owner,warehouse,parent,data FROM entities", null)) {
      while (rows.moveToNext()) {
        Map<String, Object> row =
            Json.map(
                Json.obj(
                    "id",
                    rows.getString(0),
                    "kind",
                    rows.getString(1),
                    "owner",
                    rows.isNull(2) ? null : rows.getString(2),
                    "warehouse",
                    rows.isNull(3) ? null : rows.getString(3),
                    "parent",
                    rows.isNull(4) ? null : rows.getString(4),
                    "data",
                    new JSONObject(rows.getString(5))));
        String id = rows.getString(0);
        var original = originals.get(id);
        Set<String> references = SeedCleanupPlanner.references(row);
        if (original != null) references.addAll(SeedCleanupPlanner.references(original));
        records.add(
            new SeedCleanupPlanner.Record(
                id,
                rows.getString(1),
                original != null,
                original != null && SeedCleanupPlanner.same(original, row),
                references));
      }
    }
    Set<String> external = new HashSet<>();
    try (Cursor rows = db.rawQuery("SELECT result FROM receipts", null)) {
      while (rows.moveToNext()) external.addAll(SeedCleanupPlanner.references(rows.getString(0)));
    }
    var plan = new SeedCleanupPlanner().plan(records, external);
    if (!plan.getRemovable().isEmpty() && backup == null)
      throw new IllegalStateException("Recovery backup required before seeded cleanup");
    long before;
    try (Cursor rows = db.rawQuery("SELECT COUNT(*) FROM market_observations", null)) {
      rows.moveToFirst();
      before = rows.getLong(0);
    }
    db.execSQL("PRAGMA defer_foreign_keys=ON");
    Map<String, Integer> removed = new LinkedHashMap<>();
    for (var entry : plan.getRemovable().entrySet()) {
      int count = 0;
      for (String id : entry.getValue()) count += db.delete("entities", "id=?", new String[] {id});
      removed.put(entry.getKey(), count);
    }
    try (Cursor rows = db.rawQuery("PRAGMA foreign_key_check", null)) {
      if (rows.moveToFirst()) throw new IllegalStateException("Cleanup integrity check failed");
    }
    try (Cursor rows = db.rawQuery("SELECT COUNT(*) FROM market_observations", null)) {
      rows.moveToFirst();
      if (before != rows.getLong(0))
        throw new IllegalStateException("Historical observations must remain unchanged");
    }
    try (Cursor rows =
        db.rawQuery(
            "SELECT id,data,revision FROM users WHERE email='market@stockpilot.demo'", null)) {
      if (rows.moveToFirst()) {
        JSONObject user = new JSONObject(rows.getString(1));
        if (user.optString("role").equals("MARKET_REPRESENTATIVE")) {
          long revision = rows.getLong(2) + 1;
          user.put("role", "MARKET_ADMIN").put("authenticationVersion", revision);
          db.execSQL(
              "UPDATE users SET data=?,revision=? WHERE id=?",
              new Object[] {user.toString(), revision, rows.getString(0)});
        }
      }
    }
    db.execSQL(
        "INSERT INTO local_maintenance_runs VALUES(6,?,?,?,?,?)",
        new Object[] {
          LocalStore.now(),
          backup == null ? "NEW_CATALOG_ONLY_DATABASE" : backup,
          new JSONObject(removed).toString(),
          new JSONObject(plan.getRetained()).toString(),
          "OWNER_AUTHORIZED_LOCAL_V6_UPGRADE"
        });
  }
}
