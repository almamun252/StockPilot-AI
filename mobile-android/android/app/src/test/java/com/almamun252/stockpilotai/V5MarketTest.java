package com.almamun252.stockpilotai;

import static org.junit.Assert.*;

import java.util.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, manifest = Config.NONE)
public class V5MarketTest {
  @Test
  public void additiveUpgradeRetainsRecordsAndUsesNativeReporting() throws Exception {
    var context = RuntimeEnvironment.getApplication();
    context.deleteDatabase("stockpilot-android.sqlite3");
    var old = new LocalStore(context, 1);
    var db = old.getWritableDatabase();
    Map<String, String> preserved = new HashMap<>();
    try (var rows = db.rawQuery("SELECT id,data FROM entities", null)) {
      while (rows.moveToNext()) preserved.put(rows.getString(0), rows.getString(1));
    }
    Map<String, String> passwords = new HashMap<>();
    try (var rows = db.rawQuery("SELECT id,password_hash FROM users", null)) {
      while (rows.moveToNext()) passwords.put(rows.getString(0), rows.getString(1));
    }
    old.close();
    long start = System.nanoTime();
    var api = new LocalApi(context, 2);
    db = api.store.getWritableDatabase();
    System.out.println("V5 native upgrade milliseconds=" + (System.nanoTime() - start) / 1000000);
    try (var rows = db.rawQuery("SELECT id,data FROM entities", null)) {
      while (rows.moveToNext())
        if (preserved.containsKey(rows.getString(0)))
          assertEquals(preserved.get(rows.getString(0)), rows.getString(1));
    }
    try (var rows = db.rawQuery("SELECT id,password_hash FROM users", null)) {
      while (rows.moveToNext())
        if (passwords.containsKey(rows.getString(0)))
          assertEquals(passwords.get(rows.getString(0)), rows.getString(1));
    }
    assertEquals(2, db.getVersion());
    try (var rows = db.rawQuery("PRAGMA foreign_key_check", null)) {
      assertFalse(rows.moveToFirst());
    }
    try (var rows =
        db.rawQuery(
            "SELECT COUNT(*),MIN(observed_on),MAX(observed_on) FROM market_observations", null)) {
      rows.moveToFirst();
      assertTrue(rows.getInt(0) >= 15 * 30 * 180 * 2);
      System.out.println(
          "V5 native observations="
              + rows.getInt(0)
              + " dates="
              + rows.getString(1)
              + ".."
              + rows.getString(2));
    }
    call(
        api,
        "POST",
        "/auth/login",
        Json.obj("email", "market@stockpilot.demo", "password", "Demo@123"));
    JSONObject dashboard = (JSONObject) call(api, "GET", "/v5/reporting", null);
    assertEquals(2, dashboard.getJSONArray("assignments").length());
    String market = dashboard.getJSONArray("assignments").getJSONObject(0).getString("market_id");
    JSONObject product =
        ((JSONObject) call(api, "GET", "/v5/catalog/products?q=আলু", null))
            .getJSONArray("items")
            .getJSONObject(0);
    JSONObject payload =
        Json.obj(
            "marketId",
            market,
            "observedOn",
            LocalStore.today().toString(),
            "rows",
            new JSONArray()
                .put(
                    Json.obj(
                        "productId",
                        product.getString("id"),
                        "priceType",
                        "WHOLESALE",
                        "priceBdtPerKg",
                        "42",
                        "sourceNote",
                        "Isolated native demo report")));
    JSONObject result = (JSONObject) call(api, "POST", "/v5/reports/publish", payload);
    assertEquals(0, result.getJSONArray("errors").length());
    assertEquals(1, result.getJSONArray("saved").length());
    var series =
        api.store.marketSeries(product.getString("id"), market, "WHOLESALE", "ACTUAL", null, null);
    assertEquals(1, series.size());
    assertEquals("UNREVIEWED", series.get(0).getString("verification"));
    assertEquals(1, series.get(0).getInt("demo_environment"));
    assertEquals(
        180,
        api.store
            .marketSeries(product.getString("id"), market, "WHOLESALE", "SIMULATED", null, null)
            .size());
    try {
      call(api, "GET", "/financial-summary", null);
      fail("Representative financial access");
    } catch (NativeFailure failure) {
      assertEquals(403, failure.status);
    }
    JSONObject mustard =
        ((JSONObject) call(api, "GET", "/v5/catalog/products?q=Mustard", null))
            .getJSONArray("items")
            .getJSONObject(0);
    for (String algorithm :
        List.of("SIMPLE_MOVING_AVERAGE", "WEIGHTED_MOVING_AVERAGE", "LINEAR_REGRESSION")) {
      var forecast =
          (JSONObject)
              call(
                  api,
                  "POST",
                  "/forecasts",
                  Json.obj(
                      "productId",
                      mustard.getString("id"),
                      "marketId",
                      market,
                      "priceType",
                      "WHOLESALE",
                      "provenance",
                      "SIMULATED",
                      "algorithm",
                      algorithm,
                      "windowDays",
                      30,
                      "horizonDays",
                      7,
                      "cutoff",
                      LocalStore.today().toString()));
      assertTrue(forecast.has("predictedPriceBdtPerKg"));
      assertEquals(30, forecast.getJSONArray("inputSources").length());
    }
    String reportId = result.getJSONArray("saved").getJSONObject(0).getString("id"),
        representative = api.auth.current().getString("id");
    call(
        api,
        "POST",
        "/auth/login",
        Json.obj("email", "admin@stockpilot.demo", "password", "Demo@123"));
    call(
        api,
        "POST",
        "/v5/review/" + reportId,
        Json.obj("action", "VERIFY", "reason", "Isolated native administrator review"));
    assertEquals(
        "VERIFIED",
        api.store
            .marketSeries(product.getString("id"), market, "WHOLESALE", "ACTUAL", null, null)
            .get(0)
            .getString("verification"));
    call(
        api,
        "POST",
        "/v5/assignments",
        Json.obj("representativeId", representative, "marketId", market, "active", false));
    call(
        api,
        "POST",
        "/auth/login",
        Json.obj("email", "market@stockpilot.demo", "password", "Demo@123"));
    try {
      call(api, "POST", "/v5/reports/publish", payload);
      fail("Assignment removal must take immediate effect");
    } catch (NativeFailure failure) {
      assertEquals(403, failure.status);
    }
    call(
        api,
        "POST",
        "/auth/login",
        Json.obj("email", "farmer@stockpilot.demo", "password", "Demo@123"));
    var visible =
        (JSONObject)
            call(
                api,
                "GET",
                "/v4/market-prices?marketId=" + market + "&priceType=WHOLESALE&provenance=ACTUAL",
                null);
    assertEquals(1, visible.getJSONArray("items").length());
    assertEquals(
        "42.000000", visible.getJSONArray("items").getJSONObject(0).getString("priceBdtPerKg"));
    long count;
    try (var rows = db.rawQuery("SELECT COUNT(*) FROM market_observations", null)) {
      rows.moveToFirst();
      count = rows.getLong(0);
    }
    api.store.close();
    api = new LocalApi(context, 2);
    try (var rows =
        api.store
            .getReadableDatabase()
            .rawQuery("SELECT COUNT(*) FROM market_observations", null)) {
      rows.moveToFirst();
      assertEquals(count, rows.getLong(0));
    }
    api.store.close();
  }

  Object call(LocalApi api, String method, String path, JSONObject body) throws Exception {
    return api.request(method, path, body, UUID.randomUUID().toString(), -1);
  }
}
