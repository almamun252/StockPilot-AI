package com.almamun252.stockpilotai;

import android.database.Cursor;
import java.util.*;
import org.json.*;

final class Access {
  final LocalStore store;
  final JSONObject user;
  final String id, role;

  Access(LocalStore store, JSONObject user) throws Exception {
    this.store = store;
    this.user = user;
    id = user.getString("id");
    role = user.getString("role");
  }

  void admin() {
    if (!role.equals("SYSTEM_ADMIN")) deny();
  }

  void marketAdmin(){if(!Set.of("SYSTEM_ADMIN","MARKET_ADMIN").contains(role))deny();}
  void manageUser(String targetRole){if(!role.equals("SYSTEM_ADMIN")&&!(role.equals("MARKET_ADMIN")&&targetRole.equals("MARKET_REPRESENTATIVE")))deny();}
  void manager(String warehouse) {
    if (!role.equals("WAREHOUSE_MANAGER") || !store.assigned(warehouse, id, false)) deny();
  }

  void operator(String warehouse) {
    if (!Set.of("WAREHOUSE_MANAGER", "WAREHOUSE_STAFF").contains(role)
        || !store.assigned(warehouse, id, false)) deny();
  }

  void ownerWarehouse(String warehouse) {
    manager(warehouse);
    if (!store.assigned(warehouse, id, true)) deny();
  }

  void eligible() throws Exception {
    if (!Set.of("FARMER", "TRADER").contains(role)
        && !(role.equals("WAREHOUSE_MANAGER") && !warehouses(true).isEmpty())) deny();
  }

  List<JSONObject> warehouses(boolean owned) throws Exception {
    List<JSONObject> result = new ArrayList<>();
    for (var warehouse : store.all("warehouses"))
      if (store.assigned(warehouse.getString("id"), id, owned)) result.add(warehouse);
    return result;
  }

  boolean canRead(String entity) throws Exception {
    String kind = store.kind(entity);
    if (Set.of(
            "products",
            "product-categories",
            "warehouses",
            "storage-units",
            "markets",
            "observations",
            "forecasts",
            "rates")
        .contains(kind)) return true;
    try (Cursor cursor =
        store
            .getReadableDatabase()
            .rawQuery("SELECT owner,warehouse FROM entities WHERE id=?", new String[] {entity})) {
      if (!cursor.moveToFirst()) return false;
      String owner = cursor.getString(0), warehouse = cursor.getString(1);
      if (id.equals(owner)) return true;
      if (Set.of(
              "owned",
              "locations",
              "conditions",
              "product-expenses",
              "personal-sales",
              "owned-movements",
              "notifications",
              "guidance",
              "projections")
          .contains(kind)) return false;
      if (role.equals("SYSTEM_ADMIN")) return false;
      if (role.equals("WAREHOUSE_STAFF")
          && Set.of("invoices", "invoice-items", "payments", "sales", "warehouse-expenses")
              .contains(kind)) return false;
      return warehouse != null && store.assigned(warehouse, id, false);
    }
  }

  JSONObject require(String entity) throws Exception {
    if (!canRead(entity)) deny();
    return store.get(entity);
  }

  JSONObject own(String entity) throws Exception {
    JSONObject row = require(entity);
    try (Cursor cursor =
        store
            .getReadableDatabase()
            .rawQuery("SELECT owner FROM entities WHERE id=?", new String[] {entity})) {
      cursor.moveToFirst();
      if (!id.equals(cursor.getString(0))) deny();
    }
    return row;
  }

  static void deny() {
    throw new NativeFailure(403, "This local account does not have permission for that record");
  }
}
