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
public class V4ExperienceTest {
  @Test
  public void v4PreviewsPartialFullSalesAndDatabaseReopenKeepExistingAccounts() throws Exception {
    var context = RuntimeEnvironment.getApplication();
    context.deleteDatabase("stockpilot-android.sqlite3");
    LocalApi api = new LocalApi(context, 2);
    request(
        api,
        "POST",
        "/auth/login",
        Json.obj("email", "farmer@stockpilot.demo", "password", "Demo@123"));
    String product = api.store.all("products").get(0).getString("id");
    JSONObject place =
        (JSONObject)
            request(
                api,
                "POST",
                "/v3/locations",
                Json.obj(
                    "name",
                    "Isolated V4",
                    "storageType",
                    "HOME",
                    "environment",
                    "UNKNOWN",
                    "ventilation",
                    "UNKNOWN",
                    "active",
                    true));
    JSONObject unknown =
        (JSONObject)
            request(
                api,
                "POST",
                "/v3/stocks",
                Json.obj(
                    "productId",
                    product,
                    "locationId",
                    place.getString("id"),
                    "origin",
                    "OTHER",
                    "storedOn",
                    LocalStore.today().toString(),
                    "quantityKg",
                    "1",
                    "costsComplete",
                    false,
                    "condition",
                    "UNKNOWN"));
    JSONObject quote =
        (JSONObject)
            request(
                api,
                "POST",
                "/v4/sale-review",
                Json.obj(
                    "context",
                    "OWNED",
                    "id",
                    unknown.getString("id"),
                    "quantityKg",
                    "1",
                    "priceBdtPerKg",
                    "100"));
    assertTrue(quote.isNull("profitBdt"));
    JSONObject stock =
        (JSONObject)
            request(
                api,
                "POST",
                "/v3/stocks",
                Json.obj(
                    "productId",
                    product,
                    "locationId",
                    place.getString("id"),
                    "origin",
                    "OTHER",
                    "storedOn",
                    LocalStore.today().toString(),
                    "quantityKg",
                    "3",
                    "acquisitionBdt",
                    "100.01",
                    "transportBdt",
                    "0",
                    "handlingBdt",
                    "0",
                    "costsComplete",
                    true,
                    "condition",
                    "NORMAL"));
    String id = stock.getString("id");
    JSONObject review =
        (JSONObject)
            request(
                api,
                "POST",
                "/v4/sale-review",
                Json.obj(
                    "context",
                    "OWNED",
                    "id",
                    id,
                    "quantityKg",
                    "1",
                    "priceBdtPerKg",
                    "100",
                    "transportBdt",
                    "0",
                    "handlingBdt",
                    "0",
                    "otherBdt",
                    "0"));
    assertEquals("33.34", review.getString("allocatedCostBdt"));
    JSONObject sale =
        Json.obj(
            "quantityKg",
            "1",
            "priceBdtPerKg",
            "100",
            "transportBdt",
            "0",
            "handlingBdt",
            "0",
            "otherBdt",
            "0",
            "soldOn",
            LocalStore.today().toString());
    String key = UUID.randomUUID().toString();
    api.request("POST", "/v3/stocks/" + id + "/sales", sale, key, -1);
    api.request("POST", "/v3/stocks/" + id + "/sales", sale, key, -1);
    sale.put("quantityKg", "2");
    JSONObject sold = (JSONObject) request(api, "POST", "/v3/stocks/" + id + "/sales", sale);
    assertEquals("0.000", sold.getString("quantityKg"));
    assertEquals("199.99", sold.getString("realizedProfitBdt"));
    JSONObject accounts = (JSONObject) request(api, "GET", "/v4/accounts", null);
    assertNotNull(accounts.getJSONArray("transactions"));
    api.store.close();
    api = new LocalApi(context, 2);
    assertEquals(
        "0.000",
        ((JSONObject) request(api, "GET", "/v3/stocks/" + id, null)).getString("quantityKg"));
    try (var cursor = api.store.getReadableDatabase().rawQuery("PRAGMA user_version", null)) {
      cursor.moveToFirst();
      assertEquals(2, cursor.getInt(0));
    }
    try (var cursor =
        api.store.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM users", null)) {
      cursor.moveToFirst();
      assertEquals(22, cursor.getInt(0));
    }
    api.store.close();
  }

  private Object request(LocalApi api, String method, String path, JSONObject body)
      throws Exception {
    return api.request(method, path, body, UUID.randomUUID().toString(), -1);
  }
}
