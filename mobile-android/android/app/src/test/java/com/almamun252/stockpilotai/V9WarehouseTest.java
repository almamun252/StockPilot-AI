package com.almamun252.stockpilotai;

import static org.junit.Assert.*;

import java.math.BigDecimal;
import java.util.UUID;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, manifest = Config.NONE)
public class V9WarehouseTest {
  @Test
  public void assignedWarehouseHasConsistentCapacityAndStaffCannotReadAccounts() throws Exception {
    var context = RuntimeEnvironment.getApplication();
    context.deleteDatabase("stockpilot-android.sqlite3");
    var api = new LocalApi(context, 2);
    try {
      api.request(
          "POST",
          "/auth/login",
          Json.obj("email", "staff@stockpilot.demo", "password", "Demo@123"),
          UUID.randomUUID().toString(),
          -1);
      var workspace = (JSONObject) api.request("GET", "/v3/workspace", null, null, -1);
      assertEquals(0, workspace.getJSONArray("warehouses").length());
      var assigned = workspace.getJSONArray("assignedWarehouses");
      assertTrue(assigned.length() > 0);
      String id = assigned.getJSONObject(0).getString("id");
      var warehouse = (JSONObject) api.request("GET", "/warehouses/" + id, null, null, -1);
      BigDecimal capacity = Json.decimal(warehouse, "capacityKg");
      BigDecimal occupied = Json.decimal(warehouse, "occupiedCapacityKg");
      assertTrue(capacity.signum() > 0);
      assertEquals(0, capacity.subtract(occupied).compareTo(Json.decimal(warehouse, "availableCapacityKg")));
      assertThrows(
          NativeFailure.class,
          () -> api.request("GET", "/financial-summary?warehouseId=" + id, null, null, -1));
      api.request(
          "POST",
          "/auth/login",
          Json.obj("email", "manager@stockpilot.demo", "password", "Demo@123"),
          UUID.randomUUID().toString(),
          -1);
      var manager = (JSONObject) api.request("GET", "/v3/workspace", null, null, -1);
      String owned = manager.getJSONArray("warehouses").getJSONObject(0).getString("id");
      var business = (JSONObject)
          api.request("GET", "/v3/warehouses/" + owned + "/business", null, null, -1);
      assertTrue(business.getInt("recordedConditionConcerns") >= 0);
    } finally {
      api.store.close();
    }
  }
}
