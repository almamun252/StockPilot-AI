package com.almamun252.stockpilotai;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import org.json.*;

/**
 * Android-private persistence. Relationships use real SQLite foreign keys; mutations are atomic.
 */
final class LocalStore extends SQLiteOpenHelper {
  private final Context context;
  private final int schemaVersion;
  private String marketThreshold;
  private String recoveryBackup;
  java.util.function.Consumer<String> progress = stage -> {};

  LocalStore(Context context) {
    this(context, 5);
  }

  LocalStore(Context context, int version) {
    super(context, "stockpilot-android.sqlite3", null, version);
    schemaVersion = version;
    this.context = context;
  }

  String marketAnomalyThreshold() throws Exception {
    // The bundled policy configures the same Java validator used by the web application.
    if (marketThreshold == null) {
      try (var input = context.getAssets().open("market-v5-catalog.json")) {
        marketThreshold =
            new JSONObject(new String(input.readAllBytes(), StandardCharsets.UTF_8))
                .optString("anomalyThreshold", "0.5");
      }
    }
    return marketThreshold;
  }

  @Override
  public void onConfigure(SQLiteDatabase db) {
    db.setForeignKeyConstraintsEnabled(true);
    if (schemaVersion >= 3 && db.getVersion() > 0 && db.getVersion() < 3)
      recoveryBackup = NativeV6Maintenance.backup(context, db);
    if (schemaVersion >= 4 && db.getVersion() == 3) backupUpgrade(db,"v10");
    if (schemaVersion >= 5 && db.getVersion() == 4) backupUpgrade(db,"v12");
  }

  private void backupUpgrade(SQLiteDatabase db,String release) {
    var directory=new java.io.File(context.getFilesDir(),"recovery");
    if (!directory.isDirectory() && !directory.mkdirs()) throw new IllegalStateException("Booking recovery directory unavailable");
    var backup=new java.io.File(directory,"before-"+release+"-"+UUID.randomUUID()+".sqlite3");
    db.execSQL("VACUUM INTO ?",new Object[]{backup.getAbsolutePath()});
    if (!backup.isFile() || backup.length()==0) throw new IllegalStateException("Booking recovery backup failed");
  }

  @Override
  public void onCreate(SQLiteDatabase db) {
    progress.accept("DATABASE");
    db.execSQL(
        "CREATE TABLE users(id TEXT PRIMARY KEY,email TEXT UNIQUE COLLATE NOCASE NOT"
            + " NULL,password_hash TEXT NOT NULL,data TEXT NOT NULL,revision INTEGER NOT NULL"
            + " DEFAULT 0)");
    db.execSQL(
        "CREATE TABLE entities(id TEXT PRIMARY KEY,kind TEXT NOT NULL,owner TEXT REFERENCES"
            + " users(id),warehouse TEXT REFERENCES entities(id) DEFERRABLE INITIALLY"
            + " DEFERRED,parent TEXT REFERENCES entities(id) DEFERRABLE INITIALLY DEFERRED,data"
            + " TEXT NOT NULL)");
    db.execSQL("CREATE INDEX entity_kind_owner ON entities(kind,owner)");
    db.execSQL(
        "CREATE TABLE assignments(warehouse TEXT REFERENCES entities(id),user_id TEXT REFERENCES"
            + " users(id),owned INTEGER NOT NULL,PRIMARY KEY(warehouse,user_id))");
    db.execSQL(
        "CREATE TABLE receipts(actor TEXT REFERENCES users(id),request_key TEXT NOT"
            + " NULL,fingerprint TEXT NOT NULL,result TEXT NOT NULL,PRIMARY"
            + " KEY(actor,request_key))");
    db.execSQL(
        "CREATE TABLE audit(id TEXT PRIMARY KEY,actor TEXT REFERENCES users(id),operation TEXT NOT"
            + " NULL,created_at TEXT NOT NULL)");
    db.execSQL(
        "CREATE TRIGGER audit_no_update BEFORE UPDATE ON audit BEGIN SELECT RAISE(ABORT,'Retained"
            + " audit');END");
    db.execSQL(
        "CREATE TRIGGER audit_no_delete BEFORE DELETE ON audit BEGIN SELECT RAISE(ABORT,'Retained"
            + " audit');END");
    db.execSQL(
        "CREATE TABLE sessions(token TEXT PRIMARY KEY,user_id TEXT REFERENCES users(id),revision"
            + " INTEGER NOT NULL,expires_at INTEGER NOT NULL)");
    db.execSQL(
        "CREATE TABLE credentials(owner TEXT PRIMARY KEY REFERENCES users(id),encrypted TEXT NOT"
            + " NULL,iv TEXT NOT NULL)");
    db.execSQL("CREATE TABLE metadata(name TEXT PRIMARY KEY,value TEXT NOT NULL)");
    db.execSQL(
        "CREATE TABLE ai_usage(id TEXT PRIMARY KEY,actor TEXT REFERENCES users(id),created_at"
            + " INTEGER NOT NULL)");
    try {
      seed(db);
      if (schemaVersion >= 2) NativeMarketUpgrade.initialize(context, db, progress);
      if (schemaVersion >= 3) NativeV6Maintenance.initialize(context, db, null);
      if (schemaVersion >= 4) NativeBooking.initialize(db);
      if (schemaVersion >= 5) NativeProductChat.initialize(db);
    } catch (Exception error) {
      throw new IllegalStateException("Local synthetic initialization failed", error);
    }
  }

  @Override
  public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
    try {
      if (oldVersion < 2 && newVersion >= 2) NativeMarketUpgrade.initialize(context, db, progress);
      if (oldVersion < 3 && newVersion >= 3)
        NativeV6Maintenance.initialize(context, db, recoveryBackup);
      if (oldVersion < 4 && newVersion >= 4) NativeBooking.initialize(db);
      if (oldVersion < 5 && newVersion >= 5) NativeProductChat.initialize(db);
      if (newVersion > 5) throw new IllegalStateException("Unsupported schema upgrade");
    } catch (Exception error) {
      throw new IllegalStateException("Upgrade failed; existing data retained", error);
    }
  }

  private String nullable(JSONObject object, String key) {
    return object.isNull(key) ? null : object.optString(key, null);
  }

  private void seed(SQLiteDatabase db) throws Exception {
    if (schemaVersion < 3) {
      seedLegacy(db);
      return;
    }
    JSONObject data =
        new JSONObject(
            new String(
                context.getAssets().open("stockpilot-demo.json").readAllBytes(),
                StandardCharsets.UTF_8));
    data =
        (JSONObject)
            shift(
                data,
                java.time.temporal.ChronoUnit.DAYS.between(
                    LocalDate.parse(data.getString("initializedOn")), today()));
    Set<String> emails =
        Set.of(
            "admin@stockpilot.demo",
            "manager@stockpilot.demo",
            "staff@stockpilot.demo",
            "farmer@stockpilot.demo",
            "trader@stockpilot.demo");
    for (int i = 0; i < data.getJSONArray("users").length(); i++) {
      JSONObject user = data.getJSONArray("users").getJSONObject(i);
      if (emails.contains(user.getString("email")))
        db.execSQL(
            "INSERT INTO users(id,email,password_hash,data,revision) VALUES(?,?,?,?,0)",
            new Object[] {
              user.getString("id"),
              user.getString("email"),
              Passwords.hash("Demo@123"),
              user.toString()
            });
    }
    for (int i = 0; i < data.getJSONArray("entities").length(); i++) {
      JSONObject row = data.getJSONArray("entities").getJSONObject(i);
      if (Set.of("products", "product-categories", "markets").contains(row.getString("kind")))
        db.execSQL(
            "INSERT INTO entities(id,kind,data) VALUES(?,?,?)",
            new Object[] {
              row.getString("id"), row.getString("kind"), row.getJSONObject("data").toString()
            });
    }
    db.execSQL("INSERT INTO metadata VALUES('initializedOn',?)", new Object[] {today().toString()});
  }

  private void seedLegacy(SQLiteDatabase db) throws Exception {
    progress.accept("DEMO");
    String text =
        new String(
            context.getAssets().open("stockpilot-demo.json").readAllBytes(),
            StandardCharsets.UTF_8);
    JSONObject seed = new JSONObject(text);
    JSONArray users = seed.getJSONArray("users");
    long offset =
        java.time.temporal.ChronoUnit.DAYS.between(
            LocalDate.parse(seed.getString("initializedOn")), today());
    // Shift only this clean synthetic first-install fixture; retained data is never shifted on
    // restart.
    seed = (JSONObject) shift(seed, offset);
    users = seed.getJSONArray("users");
    for (int i = 0; i < users.length(); i++) {
      JSONObject user = users.getJSONObject(i);
      ContentValues values = new ContentValues();
      values.put("id", user.getString("id"));
      values.put("email", user.getString("email"));
      values.put("password_hash", Passwords.hash("Demo@123"));
      values.put("data", user.toString());
      values.put("revision", 0);
      db.insertOrThrow("users", null, values);
    }
    JSONArray entities = seed.getJSONArray("entities");
    for (int i = 0; i < entities.length(); i++) {
      JSONObject entity = entities.getJSONObject(i);
      ContentValues values = new ContentValues();
      values.put("id", entity.getString("id"));
      values.put("kind", entity.getString("kind"));
      values.put("owner", nullable(entity, "owner"));
      values.put("warehouse", nullable(entity, "warehouse"));
      values.put("parent", nullable(entity, "parent"));
      values.put("data", entity.getJSONObject("data").toString());
      db.insertOrThrow("entities", null, values);
    }
    JSONArray assignments = seed.getJSONArray("assignments");
    for (int i = 0; i < assignments.length(); i++) {
      var row = assignments.getJSONObject(i);
      db.execSQL(
          "INSERT INTO assignments VALUES(?,?,0)",
          new Object[] {row.getString("warehouse_id"), row.getString("user_id")});
    }
    JSONArray owners = seed.getJSONArray("ownership");
    for (int i = 0; i < owners.length(); i++) {
      var row = owners.getJSONObject(i);
      db.execSQL(
          "UPDATE assignments SET owned=1 WHERE warehouse=? AND user_id=?",
          new Object[] {row.getString("warehouse_id"), row.getString("owner_id")});
    }
    db.execSQL("INSERT INTO metadata VALUES('initializedOn',?)", new Object[] {today().toString()});
  }

  static Object shift(Object value, long days) throws Exception {
    if (value instanceof JSONObject object) {
      for (String key : new ArrayList<>(keys(object)))
        object.put(key, shift(object.get(key), days));
      return object;
    }
    if (value instanceof JSONArray array) {
      for (int i = 0; i < array.length(); i++) array.put(i, shift(array.get(i), days));
      return array;
    }
    if (value instanceof String text) {
      try {
        if (text.matches("\\d{4}-\\d{2}-\\d{2}"))
          return LocalDate.parse(text).plusDays(days).toString();
        if (text.matches("\\d{4}-\\d{2}-\\d{2}T.*Z"))
          return Instant.parse(text).plusSeconds(days * 86400).toString();
      } catch (Exception ignored) {
      }
    }
    return value;
  }

  static List<String> keys(JSONObject object) {
    List<String> result = new ArrayList<>();
    object.keys().forEachRemaining(result::add);
    return result;
  }

  static LocalDate today() {
    return LocalDate.now(ZoneId.of("Asia/Dhaka"));
  }

  static String now() {
    return Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString();
  }

  static String id() {
    return UUID.randomUUID().toString();
  }

  JSONObject get(String id) throws Exception {
    try (Cursor cursor =
        getReadableDatabase()
            .rawQuery("SELECT data,kind FROM entities WHERE id=?", new String[] {id})) {
      if (!cursor.moveToFirst()) {
        try (Cursor observation =
            getReadableDatabase()
                .rawQuery("SELECT * FROM market_observations WHERE id=?", new String[] {id})) {
          if (observation.moveToFirst()) return marketRow(observation);
        }
        throw new NativeFailure(404, "Record unavailable");
      }
      if (schemaVersion >= 2 && cursor.getString(1).equals("observations")) {
        try (Cursor observation =
            getReadableDatabase()
                .rawQuery("SELECT * FROM market_observations WHERE id=?", new String[] {id})) {
          if (observation.moveToFirst()) return marketRow(observation);
        }
      }
      return new JSONObject(cursor.getString(0));
    }
  }

  String kind(String id) {
    try (Cursor cursor =
        getReadableDatabase().rawQuery("SELECT kind FROM entities WHERE id=?", new String[] {id})) {
      if (cursor.moveToFirst()) return cursor.getString(0);
      try (Cursor observation =
          getReadableDatabase()
              .rawQuery("SELECT 1 FROM market_observations WHERE id=?", new String[] {id})) {
        return observation.moveToFirst() ? "observations" : "";
      }
    }
  }

  List<JSONObject> all(String kind) throws Exception {
    List<JSONObject> result = new ArrayList<>();
    try (Cursor cursor =
        getReadableDatabase()
            .rawQuery(
                "SELECT data FROM entities WHERE kind=? ORDER BY rowid DESC",
                new String[] {kind})) {
      while (cursor.moveToNext()) result.add(new JSONObject(cursor.getString(0)));
    }
    return result;
  }

  List<JSONObject> marketSeries(
      String product, String market, String type, String provenance, String from, String to)
      throws Exception {
    List<JSONObject> result = new ArrayList<>();
    String sql =
        "SELECT o.*,r.verification,r.demo_environment FROM market_observations o LEFT JOIN"
            + " market_reports r ON r.observation_id=o.id WHERE o.product_id=? AND o.market_id=?"
            + " AND o.price_type=? AND o.provenance=? AND o.status='ACTIVE' AND o.observed_on>=?"
            + " AND o.observed_on<=? ORDER BY o.observed_on DESC LIMIT 3661";
    try (Cursor cursor =
        getReadableDatabase()
            .rawQuery(
                sql,
                new String[] {
                  product,
                  market,
                  type,
                  provenance,
                  from == null ? "0000-01-01" : from,
                  to == null ? "9999-12-31" : to
                })) {
      while (cursor.moveToNext()) result.add(marketRow(cursor));
    }
    java.util.Collections.reverse(result);
    return result;
  }

  JSONObject marketRow(Cursor cursor) throws Exception {
    JSONObject row = new JSONObject();
    for (int i = 0; i < cursor.getColumnCount(); i++)
      row.put(
          cursor.getColumnName(i),
          cursor.isNull(i)
              ? JSONObject.NULL
              : cursor.getType(i) == Cursor.FIELD_TYPE_INTEGER
                  ? cursor.getLong(i)
                  : cursor.getString(i));
    row.put(
        "priceBdtPerKg",
        java.math.BigDecimal.valueOf(row.getLong("price_micro_bdt"), 6).toPlainString());
    row.put("origin", row.getString("provenance").equals("SIMULATED") ? "GENERATED" : "REPORTED");
    if (row.isNull("verification"))
      row.put(
          "verification",
          row.getString("provenance").equals("SIMULATED")
              ? "SIMULATED"
              : row.optInt("verified", 0) == 1 ? "MANUALLY_ATTESTED" : "UNREVIEWED");
    if (row.isNull("demo_environment")) row.put("demo_environment", 1);
    return row;
  }

  JSONObject user(String id) throws Exception {
    try (Cursor cursor =
        getReadableDatabase().rawQuery("SELECT data FROM users WHERE id=?", new String[] {id})) {
      if (!cursor.moveToFirst()) throw new NativeFailure(401, "Authentication required");
      return new JSONObject(cursor.getString(0));
    }
  }

  boolean assigned(String warehouse, String user, boolean owner) {
    try (Cursor cursor =
        getReadableDatabase()
            .rawQuery(
                "SELECT COUNT(*) FROM assignments WHERE warehouse=? AND user_id=?"
                    + (owner ? " AND owned=1" : ""),
                new String[] {warehouse, user})) {
      cursor.moveToFirst();
      return cursor.getInt(0) > 0;
    }
  }

  JSONObject save(String kind, JSONObject data, String owner, String warehouse, String parent)
      throws Exception {
    if (!data.has("id")) data.put("id", id());
    String id = data.getString("id");
    ContentValues values = new ContentValues();
    values.put("id", id);
    values.put("kind", kind);
    values.put("owner", owner);
    values.put("warehouse", warehouse);
    values.put("parent", parent);
    values.put("data", data.toString());
    getWritableDatabase().insertOrThrow("entities", null, values);
    if (kind.equals("observations")) mirrorObservation(data);
    return data;
  }

  void mirrorObservation(JSONObject row) throws Exception {
    String admin;
    try (Cursor cursor =
        getReadableDatabase()
            .rawQuery("SELECT id FROM users WHERE email='admin@stockpilot.demo'", null)) {
      cursor.moveToFirst();
      admin = cursor.getString(0);
    }
    getWritableDatabase()
        .execSQL(
            "INSERT INTO"
                + " market_observations(id,product_id,market_id,price_type,provenance,observed_on,price_micro_bdt,unit,source,source_reference,verified,created_by,created_at,status)"
                + " VALUES(?,?,?,?,?,?,?,'KG',?,?,?,?,?,'ACTIVE')",
            new Object[] {
              row.getString("id"),
              row.getString("product_id"),
              row.getString("market_id"),
              row.getString("price_type"),
              row.getString("provenance"),
              row.getString("observed_on"),
              new java.math.BigDecimal(row.getString("priceBdtPerKg"))
                  .movePointRight(6)
                  .longValueExact(),
              row.getString("source"),
              row.optString("sourceReference"),
              row.optBoolean("verified") ? 1 : 0,
              admin,
              now()
            });
  }

  void update(JSONObject data) throws Exception {
    if ("RETRACTED".equals(data.optString("status"))
        && kind(data.getString("id")).equals("observations"))
      getWritableDatabase()
          .execSQL(
              "UPDATE market_observations SET status='RETRACTED',retraction_reason=? WHERE id=?",
              new Object[] {data.optString("retractionReason"), data.getString("id")});
    ContentValues values = new ContentValues();
    values.put("data", data.toString());
    if (getWritableDatabase()
            .update("entities", values, "id=?", new String[] {data.getString("id")})
        != 1) throw new NativeFailure(404, "Record unavailable");
  }

  void audit(String actor, String operation) {
    getWritableDatabase()
        .execSQL("INSERT INTO audit VALUES(?,?,?,?)", new Object[] {id(), actor, operation, now()});
  }

  void reset() throws Exception {
    SQLiteDatabase db = getWritableDatabase();
    db.beginTransaction();
    try {
      db.execSQL("PRAGMA defer_foreign_keys=ON");
      db.execSQL("DROP TRIGGER audit_no_delete");
      db.execSQL("DROP TRIGGER market_report_events_no_delete");
      if (schemaVersion>=5) db.delete("product_conversations",null,null);
      if (schemaVersion>=4) {
        db.delete("booking_events",null,null);
        db.delete("booking_plans",null,null);
      }
      for (String table :
          List.of(
              "market_reporting_receipts",
              "market_report_events",
              "market_reports",
              "market_assignments",
              "market_observations",
              "catalog_localizations",
              "market_seed_members",
              "market_seed_versions")) db.delete(table, null, null);

      for (String table :
          List.of(
              "credentials",
              "sessions",
              "receipts",
              "ai_usage",
              "audit",
              "assignments",
              "entities",
              "users",
              "metadata")) db.delete(table, null, null);
      if (schemaVersion >= 3) db.delete("local_maintenance_runs", null, null);
      seed(db);
      NativeMarketUpgrade.initialize(context, db, progress);
      if (schemaVersion >= 3) NativeV6Maintenance.initialize(context, db, null);
      db.execSQL(
          "CREATE TRIGGER market_report_events_no_delete BEFORE DELETE ON market_report_events"
              + " BEGIN SELECT RAISE(ABORT,'Retained reporting audit');END");
      db.execSQL(
          "CREATE TRIGGER audit_no_delete BEFORE DELETE ON audit BEGIN SELECT RAISE(ABORT,'Retained"
              + " audit');END");
      db.setTransactionSuccessful();
    } finally {
      db.endTransaction();
    }
  }
}
