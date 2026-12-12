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
  java.util.function.Consumer<String> progress = stage -> {};

  LocalStore(Context context) {
    super(context, "stockpilot-android.sqlite3", null, 1);
    this.context = context;
  }

  @Override
  public void onConfigure(SQLiteDatabase db) {
    db.setForeignKeyConstraintsEnabled(true);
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
    } catch (Exception error) {
      throw new IllegalStateException("Local synthetic initialization failed", error);
    }
  }

  @Override
  public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
    throw new IllegalStateException("Unsupported local schema upgrade; existing data retained");
  }

  private String nullable(JSONObject object, String key) {
    return object.isNull(key) ? null : object.optString(key, null);
  }

  private void seed(SQLiteDatabase db) throws Exception {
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

  private Object shift(Object value, long days) throws Exception {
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
        getReadableDatabase().rawQuery("SELECT data FROM entities WHERE id=?", new String[] {id})) {
      if (!cursor.moveToFirst()) throw new NativeFailure(404, "Record unavailable");
      return new JSONObject(cursor.getString(0));
    }
  }

  String kind(String id) {
    try (Cursor cursor =
        getReadableDatabase().rawQuery("SELECT kind FROM entities WHERE id=?", new String[] {id})) {
      return cursor.moveToFirst() ? cursor.getString(0) : "";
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
    return data;
  }

  void update(JSONObject data) throws Exception {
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
      seed(db);
      db.execSQL(
          "CREATE TRIGGER audit_no_delete BEFORE DELETE ON audit BEGIN SELECT RAISE(ABORT,'Retained"
              + " audit');END");
      db.setTransactionSuccessful();
    } finally {
      db.endTransaction();
    }
  }
}
