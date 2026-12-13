package com.almamun252.stockpilotai;

import static org.junit.Assert.*;

import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, manifest = Config.NONE)
public class V8MarketReviewTest {
  @Test
  public void previewDoesNotSaveAndDiscardPreservesDraftAudit() throws Exception {
    var context = RuntimeEnvironment.getApplication();
    context.deleteDatabase("stockpilot-android.sqlite3");
    var api = new LocalApi(context);
    try {
      request(
          api,
          "POST",
          "/auth/login",
          Json.obj("email", "market@stockpilot.demo", "password", "Demo@123"));
      var markets = (JSONObject) request(api, "GET", "/v5/catalog/markets", null);
      var products = (JSONObject) request(api, "GET", "/v5/catalog/products", null);
      String market = markets.getJSONArray("items").getJSONObject(0).getString("id");
      String product = products.getJSONArray("items").getJSONObject(0).getString("id");
      var rows =
          new JSONArray()
              .put(Json.obj("productId", product, "priceType", "WHOLESALE", "priceBdtPerKg", "40"))
              .put(Json.obj("productId", product, "priceType", "RETAIL", "priceBdtPerKg", "20"));
      var input =
          Json.obj("marketId", market, "observedOn", LocalStore.today().toString(), "rows", rows);
      var preview = (JSONObject) request(api, "POST", "/v5/reports/preview", input);
      assertTrue(preview.getJSONArray("saved").getJSONObject(1).getBoolean("needsAcknowledgment"));
      assertEquals(0, ((JSONArray) request(api, "GET", "/v5/report-page", null)).length());
      var saved = (JSONObject) request(api, "POST", "/v5/reports/draft", input);
      String id = saved.getJSONArray("saved").getJSONObject(0).getString("id");
      request(api, "POST", "/v5/reports/discard/" + id, new JSONObject());
      var detail = (JSONObject) request(api, "GET", "/v5/report-detail/" + id, null);
      assertEquals("REJECTED", detail.getString("state"));
      assertEquals("Nusrat Jahan", detail.getString("reporter"));
      assertTrue(detail.getJSONArray("events").length() >= 2);
    } finally {
      api.store.close();
    }
  }

  private Object request(LocalApi api, String method, String path, JSONObject input)
      throws Exception {
    return api.request(method, path, input, UUID.randomUUID().toString(), -1);
  }
}
