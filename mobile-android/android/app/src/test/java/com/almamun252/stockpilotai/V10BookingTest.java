package com.almamun252.stockpilotai;

import static org.junit.Assert.*;

import java.time.*;
import java.util.UUID;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, manifest = Config.NONE)
public class V10BookingTest {
  private LocalApi api;

  private JSONObject request(String path, JSONObject body) throws Exception {
    return (JSONObject)
        api.request(body == null ? "GET" : "POST", path, body, UUID.randomUUID().toString(), -1);
  }

  private JSONObject login(String role) throws Exception {
    return request(
        "/auth/login", Json.obj("email", role + "@stockpilot.demo", "password", "Demo@123"));
  }

  @Test
  public void upgradesExistingDataAndTransfersAnInspectedLotOnlyAtDeposit() throws Exception {
    var context = RuntimeEnvironment.getApplication();
    context.deleteDatabase("stockpilot-android.sqlite3");
    context.getSharedPreferences("native-session", 0).edit().clear().commit();
    api = new LocalApi(context, 3);
    try {
      String farmer = login("farmer").getString("id");
      String manager = login("manager").getString("id");
      String warehouse = LocalStore.id(), room = LocalStore.id();
      String product = null;
      for (var row : api.store.all("products"))
        if ("Potato".equals(row.optString("name"))) product = row.getString("id");
      assertNotNull(product);
      api.store.save(
          "warehouses",
          Json.obj(
              "id",
              warehouse,
              "name",
              "V10 isolated warehouse",
              "location",
              "Tangail",
              "active",
              true),
          null,
          null,
          null);
      api.store
          .getWritableDatabase()
          .execSQL("INSERT INTO assignments VALUES(?,?,?)", new Object[] {warehouse, manager, 1});
      api.store.save(
          "storage-units",
          Json.obj(
              "id",
              room,
              "warehouseId",
              warehouse,
              "code",
              "BOOKING-ROOM",
              "storageType",
              "REFRIGERATED",
              "capacityKg",
              "500",
              "minimumCelsius",
              "2",
              "maximumCelsius",
              "10",
              "hasAirflow",
              false,
              "active",
              true),
          null,
          warehouse,
          null);
      api.store.save(
          "rates",
          Json.obj(
              "storage_unit_id",
              room,
              "effective_from",
              "2020-01-01T00:00:00Z",
              "period",
              "MONTHLY_30_DAY",
              "base_micros_per_kg",
              1200000,
              "energy_micros_per_kg",
              300000,
              "ventilation_micros_per_kg",
              0),
          null,
          warehouse,
          room);
      login("farmer");
      JSONObject location =
          request(
              "/v3/locations",
              Json.obj(
                  "name",
                  "V10 stockroom",
                  "storageType",
                  "HOME",
                  "environment",
                  "NORMAL_ROOM",
                  "ventilation",
                  "UNKNOWN",
                  "active",
                  true));
      String date = LocalStore.today().toString();
      JSONObject stock =
          request(
              "/v3/stocks",
              Json.obj(
                  "productId",
                  product,
                  "locationId",
                  location.getString("id"),
                  "quantityKg",
                  "50",
                  "origin",
                  "OWN_HARVEST",
                  "originOn",
                  date,
                  "storedOn",
                  date,
                  "acquisitionBdt",
                  "500",
                  "transportBdt",
                  "0",
                  "handlingBdt",
                  "0",
                  "costsComplete",
                  true,
                  "condition",
                  "NORMAL"));
      String stockId = stock.getString("id");
      api.store.close();
      api = new LocalApi(context, 4);
      assertEquals(4, api.store.getReadableDatabase().getVersion());
      assertEquals(farmer, login("farmer").getString("id"));
      assertEquals("50.000", request("/v3/stocks/" + stockId, null).getString("quantityKg"));
      var booking =
          request(
              "/v10/bookings",
              Json.obj(
                  "productId",
                  product,
                  "warehouseId",
                  warehouse,
                  "unitId",
                  room,
                  "sourceStockId",
                  stockId,
                  "quantityKg",
                  "20",
                  "arrivalOn",
                  date,
                  "durationDays",
                  30,
                  "storageType",
                  "REFRIGERATED"));
      String bookingId = booking.getString("id"), path = "/v10/bookings/" + bookingId;
      assertEquals("30.00", booking.getJSONObject("quote").getString("estimatedTotalBdt"));
      assertThrows(NativeFailure.class, () -> request(path + "/consent", new JSONObject()));
      login("manager");
      request(path + "/consent", new JSONObject());
      assertEquals(0, api.domain.occupied(room).signum());
      request(path + "/arrive", new JSONObject());
      String intake = "/storage-requests/" + bookingId;
      var inspection =
          Json.obj(
              "receivedKg",
              "18",
              "condition",
              "GOOD",
              "accepted",
              true,
              "temperatureCelsius",
              "8",
              "packagingCondition",
              "INTACT",
              "notes",
              "Visual physical inspection");
      request(intake + "/inspections", inspection);
      request(
          intake + "/decision", Json.obj("approve", true, "reason", "Physical inspection passed"));
      request(path + "/allocate", Json.obj("unitId", room));
      request(intake + "/inspections", inspection);
      var batch =
          request(
              "/deposits",
              Json.obj(
                  "requestId",
                  bookingId,
                  "unitId",
                  room,
                  "acceptedKg",
                  "18",
                  "initialCostBdt",
                  "0",
                  "expiresOn",
                  date));
      assertEquals("180.00", batch.getString("initialCostBdt"));
      assertEquals("18.000", api.domain.occupied(room).toPlainString());
      login("farmer");
      assertEquals("32.000", request("/v3/stocks/" + stockId, null).getString("quantityKg"));
      String expected = request(path, null).getString("collectionOn");
      request(path + "/extend", Json.obj("additionalDays", 15));
      login("manager");
      var extended = request(path + "/approve-extension", new JSONObject());
      assertEquals(
          LocalDate.parse(expected).plusDays(15).toString(), extended.getString("collectionOn"));
    } finally {
      api.store.close();
    }
  }
}
