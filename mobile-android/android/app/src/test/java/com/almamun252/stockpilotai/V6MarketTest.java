package com.almamun252.stockpilotai;

import static org.junit.Assert.*;

import android.database.sqlite.SQLiteDatabase;
import java.io.File;
import java.security.MessageDigest;
import java.util.*;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, manifest = Config.NONE)
public class V6MarketTest {
  JSONObject user(LocalApi api, String email) throws Exception {
    try (var rows =
        api.store
            .getReadableDatabase()
            .rawQuery("SELECT data FROM users WHERE email=?", new String[] {email})) {
      rows.moveToFirst();
      return new JSONObject(rows.getString(0));
    }
  }

  String digest(SQLiteDatabase db) throws Exception {
    var hash = MessageDigest.getInstance("SHA-256");
    try (var rows = db.rawQuery("SELECT * FROM market_observations ORDER BY id", null)) {
      while (rows.moveToNext())
        for (int i = 0; i < rows.getColumnCount(); i++)
          hash.update(
              (rows.isNull(i) ? "<null>\u0000" : rows.getString(i) + "\u0000")
                  .getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
    return java.util.HexFormat.of().formatHex(hash.digest());
  }

  int count(SQLiteDatabase db, String table) throws Exception {
    try (var rows = db.rawQuery("SELECT COUNT(*) FROM " + table, null)) {
      rows.moveToFirst();
      return rows.getInt(0);
    }
  }

  Object post(LocalApi api, String path, JSONObject body) throws Exception {
    return api.request("POST", path, body, UUID.randomUUID().toString(), -1);
  }

  void login(LocalApi api, String email) throws Exception {
    post(api, "/auth/login", Json.obj("email", email, "password", "Demo@123"));
  }

  @Test
  public void upgradePreservesOwnerData()
      throws Exception {
    var context = RuntimeEnvironment.getApplication();
    context.deleteDatabase("stockpilot-android.sqlite3");
    var old = new LocalApi(context, 2);
    var db = old.store.getWritableDatabase();
    String hash = digest(db);
    assertEquals(259200, count(db, "market_observations"));
    JSONObject changed = old.store.all("owned").get(0);
    changed.put("variety", "Owner retained variety");
    old.store.update(changed);
    String changedId = changed.getString("id"),
        owner = user(old, "farmer@stockpilot.demo").getString("id");
    JSONObject sentinel =
        old.store.save(
            "locations",
            Json.obj("name", "Owner-created sentinel", "storage_type", "GENERAL"),
            owner,
            null,
            null);
    String password;
    try (var rows =
        db.rawQuery("SELECT password_hash FROM users WHERE email='market@stockpilot.demo'", null)) {
      rows.moveToFirst();
      password = rows.getString(0);
    }
    db.execSQL(
        "INSERT INTO credentials VALUES(?,?,?)",
        new Object[] {owner, "encrypted-preservation-fixture", "fixture-iv"});
    int oldEntities = count(db, "entities");
    old.store.close();
    var api = new LocalApi(context);
    db = api.store.getWritableDatabase();
    assertEquals(3, db.getVersion());
    assertEquals(hash, digest(db));
    assertTrue(count(db, "entities") < oldEntities);
    assertEquals("Owner retained variety", api.store.get(changedId).getString("variety"));
    assertEquals(
        "Owner-created sentinel", api.store.get(sentinel.getString("id")).getString("name"));
    try (var rows =
        db.rawQuery("SELECT password_hash FROM users WHERE email='market@stockpilot.demo'", null)) {
      rows.moveToFirst();
      assertEquals(password, rows.getString(0));
    }
    try (var rows =
        db.rawQuery("SELECT encrypted FROM credentials WHERE owner=?", new String[] {owner})) {
      rows.moveToFirst();
      assertEquals("encrypted-preservation-fixture", rows.getString(0));
    }
    try (var rows =
        db.rawQuery(
            "SELECT backup_path,removed_json,retained_json FROM local_maintenance_runs", null)) {
      assertTrue(rows.moveToFirst());
      assertTrue(new File(rows.getString(0)).length() > 0);
      System.out.println(
          "V6 Android cleanup removed=" + rows.getString(1) + " retained=" + rows.getString(2));
      assertFalse(rows.moveToNext());
    }
    try (var rows = db.rawQuery("PRAGMA foreign_key_check", null)) {
      assertFalse(rows.moveToFirst());
    }
    login(api, "market@stockpilot.demo");
    assertEquals("MARKET_ADMIN", api.auth.current().getString("role"));
    String market = api.store.all("markets").get(0).getString("id"),
        product = api.store.all("products").get(0).getString("id");
    JSONObject report =
        Json.obj(
            "marketId",
            market,
            "observedOn",
            LocalStore.today().toString(),
            "rows",
            new JSONArray()
                .put(
                    Json.obj(
                        "productId", product, "priceType", "WHOLESALE", "priceBdtPerKg", "45")));
    var published = (JSONObject) post(api, "/v5/reports/publish", report);
    assertEquals(0, published.getJSONArray("errors").length());
    var prices =
        (JSONObject) api.request("GET", "/v4/market-prices?marketId=" + market, null, "", -1);
    JSONObject selected = null;
    for (int i = 0; i < prices.getJSONArray("items").length(); i++) {
      var row = prices.getJSONArray("items").getJSONObject(i);
      if (row.getString("productId").equals(product)) selected = row;
    }
    assertNotNull(selected);
    assertEquals("ACTUAL", selected.getString("provenance"));
    assertEquals("UNAVAILABLE", selected.getString("direction"));
    try {
      post(
          api,
          "/users",
          Json.obj(
              "email",
              "escalate@fixture.test",
              "password",
              "Demo@123",
              "displayName",
              "Denied",
              "role",
              "SYSTEM_ADMIN"));
      fail("No escalation");
    } catch (NativeFailure denied) {
      assertEquals(403, denied.status);
    }
    var rep =
        (JSONObject)
            post(
                api,
                "/users",
                Json.obj(
                    "email",
                    "representative@fixture.test",
                    "password",
                    "Demo@123",
                    "displayName",
                    "New representative",
                    "role",
                    "MARKET_REPRESENTATIVE"));
    String repId = rep.getString("id");
    post(
        api,
        "/v5/assignments",
        Json.obj("representativeId", repId, "marketId", market, "active", true));
    login(api, "representative@fixture.test");
    String other = api.store.all("markets").get(1).getString("id");
    try {
      post(api, "/v5/reports/publish", new JSONObject(report.toString()).put("marketId", other));
      fail("Assignment required");
    } catch (NativeFailure denied) {
      assertEquals(403, denied.status);
    }
    try {
      api.request("GET", "/v3/stocks", null, "", -1);
      fail("No private financial access");
    } catch (NativeFailure denied) {
      assertEquals(403, denied.status);
    }
    api.store.close();
    var again = new LocalApi(context);
    assertEquals(1, count(again.store.getReadableDatabase(), "local_maintenance_runs"));
    again.store.close();
  }

  @Test
  public void newVersionThreeDatabaseContainsNoAutomaticBusinessActivity() throws Exception {
    var context = RuntimeEnvironment.getApplication();
    context.deleteDatabase("stockpilot-android.sqlite3");
    var api = new LocalApi(context);
    var db = api.store.getWritableDatabase();
    assertEquals(259200, count(db, "market_observations"));
    for (String kind :
        List.of("owned", "batches", "storage-requests", "invoices", "sales", "notifications"))
      assertTrue(kind, api.store.all(kind).isEmpty());
    assertEquals("MARKET_ADMIN", user(api, "market@stockpilot.demo").getString("role"));
    api.store.close();
  }
}
