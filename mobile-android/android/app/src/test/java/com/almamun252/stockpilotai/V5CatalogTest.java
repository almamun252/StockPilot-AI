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
public class V5CatalogTest {
  @Test
  public void localizedCreationReplaysAndProtectedResetStillWorks() throws Exception {
    var context = RuntimeEnvironment.getApplication();
    context.deleteDatabase("stockpilot-android.sqlite3");
    var api = new LocalApi(context, 2);
    call(api, "/auth/login", Json.obj("email", "admin@stockpilot.demo", "password", "Demo@123"));
    JSONObject input =
        Json.obj(
            "nameEn",
            "Isolated test market",
            "nameBn",
            "পরীক্ষার বাজার",
            "regionEn",
            "Dhaka",
            "regionBn",
            "ঢাকা",
            "district",
            "Dhaka",
            "location",
            "Dhaka",
            "active",
            true);
    String key = UUID.randomUUID().toString();
    JSONObject created = (JSONObject) api.request("POST", "/v5/catalog/markets", input, key, -1);
    JSONObject replay = (JSONObject) api.request("POST", "/v5/catalog/markets", input, key, -1);
    assertEquals(created.getString("id"), replay.getString("id"));
    var list =
        (JSONObject)
            api.request(
                "GET", "/v5/catalog/markets?q=" + android.net.Uri.encode("পরীক্ষার"), null, "", -1);
    assertEquals(1, list.getJSONArray("items").length());
    call(api, "/auth/login", Json.obj("email", "market@stockpilot.demo", "password", "Demo@123"));
    var dashboard = (JSONObject) api.request("GET", "/v5/reporting", null, "", -1);
    String market = dashboard.getJSONArray("assignments").getJSONObject(0).getString("market_id");
    String representative = api.auth.current().getString("id");
    String product = api.store.all("products").get(0).getString("id");
    call(
        api,
        "/v5/reports/publish",
        Json.obj(
            "marketId",
            market,
            "observedOn",
            LocalStore.today().toString(),
            "rows",
            new JSONArray()
                .put(
                    Json.obj(
                        "productId", product, "priceType", "WHOLESALE", "priceBdtPerKg", "50"))));
    assertEquals(
        119,
        ((JSONObject) api.request("GET", "/v5/reporting", null, "", -1))
            .getInt("remainingEntries"));
    call(api, "/auth/login", Json.obj("email", "admin@stockpilot.demo", "password", "Demo@123"));
    call(
        api,
        "/v5/assignments",
        Json.obj("representativeId", representative, "marketId", market, "active", false));
    call(api, "/auth/login", Json.obj("email", "market@stockpilot.demo", "password", "Demo@123"));
    assertEquals(
        60,
        ((JSONObject) api.request("GET", "/v5/reporting", null, "", -1))
            .getInt("remainingEntries"));
    call(api, "/auth/login", Json.obj("email", "admin@stockpilot.demo", "password", "Demo@123"));
    try {
      call(api, "/mobile/reset", Json.obj("confirmation", "WRONG"));
      fail("Reset needs confirmation");
    } catch (NativeFailure failure) {
      assertEquals(400, failure.status);
    }
    call(api, "/mobile/reset", Json.obj("confirmation", "RESET"));
    call(api, "/auth/login", Json.obj("email", "admin@stockpilot.demo", "password", "Demo@123"));
    var reset = (JSONObject) api.request("GET", "/v5/catalog/markets?size=100", null, "", -1);
    assertEquals(24, reset.getJSONArray("items").length());
    try (var rows = api.store.getReadableDatabase().rawQuery("PRAGMA foreign_key_check", null)) {
      assertFalse(rows.moveToFirst());
    }
    api.store.close();
  }

  Object call(LocalApi api, String path, JSONObject body) throws Exception {
    return api.request("POST", path, body, UUID.randomUUID().toString(), -1);
  }
}
