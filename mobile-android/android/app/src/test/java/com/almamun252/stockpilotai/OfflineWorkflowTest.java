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
public class OfflineWorkflowTest {
  LocalApi api;

  @Before
  public void open() {
    var context = RuntimeEnvironment.getApplication();
    context.deleteDatabase("stockpilot-android.sqlite3");
    context.getSharedPreferences("native-session", 0).edit().clear().commit();
    api = new LocalApi(context, 2);
  }

  @After
  public void close() {
    api.store.close();
  }

  Object request(String method, String path, JSONObject body) throws Exception {
    return api.request(method, path, body, UUID.randomUUID().toString(), -1);
  }

  JSONObject login(String name) throws Exception {
    return (JSONObject)
        request(
            "POST",
            "/auth/login",
            Json.obj("email", name + "@stockpilot.demo", "password", "Demo@123"));
  }

  @Test
  public void seedIsPrivatePersistentAndAllFiveAccountsAuthenticate() throws Exception {
    try (var cursor =
        api.store.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM users", null)) {
      cursor.moveToFirst();
      assertEquals(22, cursor.getInt(0));
    }
    for (String role : List.of("admin", "manager", "staff", "farmer", "trader")) {
      assertNotNull(login(role).getString("role"));
      assertNotNull(request("GET", "/auth/me", null));
    }
    var user = api.auth.current();
    api.store.close();
    api = new LocalApi(RuntimeEnvironment.getApplication(), 2);
    assertEquals(user.getString("id"), api.auth.current().getString("id"));
    try (var cursor = api.store.getReadableDatabase().rawQuery("PRAGMA foreign_key_check", null)) {
      assertFalse(cursor.moveToFirst());
    }
  }

  @Test
  public void personalPartialAndFullSalesConserveCostAndReplayOnce() throws Exception {
    login("farmer");
    String product = api.store.all("products").get(0).getString("id");
    var location =
        (JSONObject)
            request(
                "POST",
                "/v3/locations",
                Json.obj(
                    "name",
                    "Private test store",
                    "storageType",
                    "HOME",
                    "environment",
                    "DRY",
                    "ventilation",
                    "YES",
                    "active",
                    true,
                    "capacityKg",
                    "100"));
    var stock =
        (JSONObject)
            request(
                "POST",
                "/v3/stocks",
                Json.obj(
                    "productId",
                    product,
                    "locationId",
                    location.getString("id"),
                    "origin",
                    "OWN_HARVEST",
                    "originOn",
                    LocalStore.today().toString(),
                    "storedOn",
                    LocalStore.today().toString(),
                    "quantityKg",
                    "10",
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
    String path = "/v3/stocks/" + stock.getString("id") + "/sales",
        key = UUID.randomUUID().toString();
    JSONObject sale =
        Json.obj(
            "quantityKg",
            "3",
            "priceBdtPerKg",
            "20",
            "transportBdt",
            "0",
            "handlingBdt",
            "0",
            "otherBdt",
            "0",
            "soldOn",
            LocalStore.today().toString());
    var first = (JSONObject) api.request("POST", path, sale, key, -1);
    api.request("POST", path, sale, key, -1);
    assertEquals("7.000", first.getString("quantityKg"));
    request(
        "POST",
        path,
        Json.obj(
            "quantityKg",
            "7",
            "priceBdtPerKg",
            "20",
            "transportBdt",
            "0",
            "handlingBdt",
            "0",
            "otherBdt",
            "0",
            "soldOn",
            LocalStore.today().toString()));
    var result = (JSONObject) request("GET", "/v3/stocks/" + stock.getString("id"), null);
    assertEquals(0, new java.math.BigDecimal(result.getString("quantityKg")).signum());
    assertEquals(2, result.getJSONArray("sales").length());
    assertEquals(0, new java.math.BigDecimal(result.getString("remainingInvestmentBdt")).signum());
    login("trader");
    try {
      request("GET", "/v3/stocks/" + stock.getString("id"), null);
      fail();
    } catch (NativeFailure expected) {
      assertEquals(403, expected.status);
    }
  }

  @Test
  public void authorizationAndRollbackProtectInventory() throws Exception {
    login("staff");
    try {
      request("POST", "/users", Json.obj("email", "bad@example.com"));
      fail();
    } catch (NativeFailure expected) {
      assertEquals(403, expected.status);
    }
    login("farmer");
    int before = api.store.all("locations").size();
    try {
      request("POST", "/v3/locations", Json.obj("name", "Bad", "environment", "INVALID"));
      fail();
    } catch (NativeFailure expected) {
      assertEquals(400, expected.status);
    }
    assertEquals(before, api.store.all("locations").size());
    var other =
        api.store.all("owned").stream()
            .filter(row -> !row.optString("owner_id").equals(apiUser()))
            .findFirst()
            .orElseThrow();
    try {
      request(
          "POST", "/v3/stocks/" + other.getString("id") + "/sales", Json.obj("quantityKg", "1"));
      fail();
    } catch (NativeFailure expected) {
      assertEquals(403, expected.status);
    }
  }

  @Test
  public void receivingReleaseAndSubsequentSaleAreAtomicAndDoNotDeductTwice() throws Exception {
    login("manager");
    var actor = new Access(api.store, api.auth.current());
    JSONObject selectedUnit = null, selectedProduct = null;
    outer:
    for (var unit : api.store.all("storage-units"))
      if (api.store.assigned(unit.optString("warehouseId"), actor.id, false))
        for (var product : api.store.all("products"))
          if (api.domain.unit(unit).isCompatible(api.domain.product(product))
              && new java.math.BigDecimal(unit.getString("capacityKg"))
                      .subtract(api.domain.occupied(unit.getString("id")))
                      .compareTo(new java.math.BigDecimal("10"))
                  >= 0) {
            selectedUnit = unit;
            selectedProduct = product;
            break outer;
          }
    assertNotNull(selectedUnit);
    String wid = selectedUnit.getString("warehouseId");
    login("farmer");
    var intake =
        (JSONObject)
            request(
                "POST",
                "/storage-requests",
                Json.obj(
                    "productId",
                    selectedProduct.getString("id"),
                    "warehouseId",
                    wid,
                    "quantityKg",
                    "10",
                    "ownProduce",
                    true,
                    "harvestOn",
                    LocalStore.today().toString()));
    String rid = intake.getString("id");
    login("manager");
    JSONObject inspection =
        Json.obj(
            "receivedKg",
            "10",
            "condition",
            "GOOD",
            "accepted",
            true,
            "temperatureCelsius",
            "20",
            "notes",
            "Physical inspection recorded");
    request("POST", "/storage-requests/" + rid + "/inspections", inspection);
    request(
        "POST",
        "/storage-requests/" + rid + "/decision",
        Json.obj("approve", true, "reason", "Accepted inspected lot"));
    request("POST", "/storage-requests/" + rid + "/inspections", inspection);
    var batch =
        (JSONObject)
            request(
                "POST",
                "/deposits",
                Json.obj(
                    "requestId",
                    rid,
                    "unitId",
                    selectedUnit.getString("id"),
                    "acceptedKg",
                    "10",
                    "initialCostBdt",
                    "100",
                    "expiresOn",
                    LocalStore.today().plusDays(30).toString()));
    String bid = batch.getString("id");
    request(
        "POST",
        "/batches/" + bid + "/quality-inspections",
        Json.obj(
            "condition",
            "GOOD",
            "observedDamagedKg",
            "0",
            "remainingShelfDays",
            30,
            "notes",
            "Fresh inspection",
            "temperatureCelsius",
            "20"));
    login("farmer");
    var withdrawal =
        (JSONObject) request("POST", "/withdrawals", Json.obj("batchId", bid, "quantityKg", "3"));
    String xid = withdrawal.getString("id");
    login("manager");
    request("POST", "/withdrawals/" + xid + "/approve", new JSONObject());
    long version = api.store.get(bid).getLong("version");
    var release =
        (JSONObject)
            api.request(
                "POST",
                "/withdrawals/" + xid + "/release",
                Json.obj("quantityKg", "3"),
                UUID.randomUUID().toString(),
                version);
    assertEquals(7000, api.store.get(bid).getLong("remaining_grams"));
    login("farmer");
    request(
        "POST",
        "/sales",
        Json.obj(
            "releaseId",
            release.getString("id"),
            "quantityKg",
            "3",
            "revenueBdt",
            "60",
            "transportBdt",
            "0",
            "otherCostBdt",
            "0"));
    assertEquals(7000, api.store.get(bid).getLong("remaining_grams"));
  }

  @Test
  public void passwordChangeRevokesSessionAndConfirmedResetRestoresOnlyAppFixture()
      throws Exception {
    login("farmer");
    request(
        "POST",
        "/auth/password",
        Json.obj("currentPassword", "Demo@123", "newPassword", "Changed123"));
    try {
      api.auth.current();
      fail();
    } catch (NativeFailure expected) {
      assertEquals(401, expected.status);
    }
    request(
        "POST",
        "/auth/login",
        Json.obj("email", "farmer@stockpilot.demo", "password", "Changed123"));
    try {
      request("POST", "/mobile/reset", Json.obj("confirmation", "RESET"));
      fail();
    } catch (NativeFailure expected) {
      assertEquals(403, expected.status);
    }
    login("admin");
    try {
      request("POST", "/mobile/reset", Json.obj("confirmation", "NO"));
      fail();
    } catch (NativeFailure expected) {
      assertEquals(400, expected.status);
    }
    request("POST", "/mobile/reset", Json.obj("confirmation", "RESET"));
    assertNotNull(login("farmer"));
  }

  @Test
  public void invoicePaymentsAndOwnerConfirmedDirectSaleUseRealLocalTransactions()
      throws Exception {
    login("manager");
    Access manager = new Access(api.store, api.auth.current());
    JSONObject batch = null;
    for (var candidate : api.store.all("batches"))
      if (manager.canRead(candidate.getString("id"))
          && api.store.assigned(candidate.getString("warehouseId"), manager.id, false)
          && Json.kg(candidate).compareTo(new java.math.BigDecimal("2")) > 0
          && !api.warehouse.saleBlocked(candidate)
          && api.store.user(candidate.getString("ownerId")).optString("status").equals("ACTIVE")) {
        batch = candidate;
        break;
      }
    assertNotNull(batch);
    String owner = batch.getString("ownerId"),
        wid = batch.getString("warehouseId"),
        bid = batch.getString("id");
    var invoice =
        (JSONObject) request("POST", "/invoices", Json.obj("ownerId", owner, "warehouseId", wid));
    String iid = invoice.getString("id");
    request(
        "POST",
        "/invoices/" + iid + "/items",
        Json.obj("description", "Approved handling", "handlingAmountBdt", "7"));
    request("POST", "/invoices/" + iid + "/issue", new JSONObject());
    request(
        "POST",
        "/invoices/" + iid + "/payments",
        Json.obj("amountBdt", "3", "receiptReference", UUID.randomUUID().toString()));
    assertEquals(
        "4.00",
        ((JSONObject) request("GET", "/invoices/" + iid, null)).getString("outstandingBdt"));
    try {
      request(
          "POST",
          "/invoices/" + iid + "/payments",
          Json.obj("amountBdt", "5", "receiptReference", UUID.randomUUID().toString()));
      fail();
    } catch (NativeFailure expected) {
      assertEquals(400, expected.status);
    }
    var customer = api.store.user(owner);
    request(
        "POST",
        "/auth/login",
        Json.obj("email", customer.getString("email"), "password", "Demo@123"));
    var withdrawal =
        (JSONObject) request("POST", "/withdrawals", Json.obj("batchId", bid, "quantityKg", "1"));
    String xid = withdrawal.getString("id");
    login("manager");
    request("POST", "/withdrawals/" + xid + "/approve", new JSONObject());
    request(
        "POST",
        "/auth/login",
        Json.obj("email", customer.getString("email"), "password", "Demo@123"));
    request(
        "POST",
        "/withdrawals/" + xid + "/sale-intents",
        Json.obj(
            "revenueBdt",
            "25",
            "transportBdt",
            "0",
            "otherCostBdt",
            "0",
            "buyerReference",
            "Local test buyer"));
    login("manager");
    long before = api.store.get(bid).getLong("remaining_grams"),
        version = api.store.get(bid).getLong("version");
    var result =
        (JSONObject)
            api.request(
                "POST",
                "/withdrawals/" + xid + "/direct-sale",
                Json.obj("quantityKg", "1"),
                UUID.randomUUID().toString(),
                version);
    assertEquals("EXECUTED", result.getString("status"));
    assertEquals(before - 1000, api.store.get(bid).getLong("remaining_grams"));
    assertFalse(result.has("revenueBdt"));
  }

  String apiUser() {
    try {
      return api.auth.current().getString("id");
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }

  @Test
  public void threeAlgorithmsUseSyntheticObservedSeriesAndAiIsOptional() throws Exception {
    login("farmer");
    var observation = api.store.all("observations").get(0);
    String product = observation.optString("productId", observation.optString("product_id")),
        market = observation.optString("marketId", observation.optString("market_id"));
    for (String algorithm :
        List.of("SIMPLE_MOVING_AVERAGE", "WEIGHTED_MOVING_AVERAGE", "LINEAR_REGRESSION")) {
      var result =
          (JSONObject)
              request(
                  "POST",
                  "/forecasts",
                  Json.obj(
                      "productId",
                      product,
                      "marketId",
                      market,
                      "priceType",
                      observation.getString("price_type"),
                      "provenance",
                      "SIMULATED",
                      "algorithm",
                      algorithm,
                      "windowDays",
                      30,
                      "horizonDays",
                      7,
                      "cutoff",
                      observation.getString("observed_on")));
      assertNotEquals("INSUFFICIENT_DATA", result.optString("status"));
      assertEquals("SIMULATED", result.getString("provenance"));
    }
    assertFalse(((JSONObject) request("GET", "/me/ai-settings", null)).getBoolean("configured"));
  }
}
