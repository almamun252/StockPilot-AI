package com.almamun252.stockpilotai;

import bd.edu.diu.stockpilot.application.catalog.StorageUnitFactory;
import bd.edu.diu.stockpilot.domain.billing.StorageRate;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.product.*;
import bd.edu.diu.stockpilot.domain.storage.*;
import bd.edu.diu.stockpilot.service.BillingService;
import java.math.*;
import java.time.*;
import java.util.*;
import org.json.*;

final class DomainBridge {
  private final LocalStore store;

  DomainBridge(LocalStore store) {
    this.store = store;
  }

  StorageUnit unit(JSONObject row) throws Exception {
    return new StorageUnitFactory()
        .create(
            row.getString("id"),
            StorageType.valueOf(row.getString("storageType")),
            new BigDecimal(row.getString("capacityKg")),
            new StorageConditions(
                new BigDecimal(row.getString("minimumCelsius")),
                new BigDecimal(row.getString("maximumCelsius")),
                row.optBoolean("hasAirflow")));
  }

  Product product(JSONObject row) throws Exception {
    JSONObject category = store.get(row.getString("categoryId"));
    Set<StorageType> types = new HashSet<>();
    JSONArray allowed = row.getJSONArray("allowedStorageTypes");
    for (int i = 0; i < allowed.length(); i++) types.add(StorageType.valueOf(allowed.getString(i)));
    return new Product(
        row.getString("id"),
        row.getString("name"),
        new ProductCategory(category.getString("id"), category.getString("name")),
        new StorageConditions(
            new BigDecimal(row.getString("minimumCelsius")),
            new BigDecimal(row.getString("maximumCelsius")),
            row.optBoolean("requiresAirflow")),
        types,
        row.optInt("shelfLifeDays", 120));
  }

  BigDecimal occupied(String unit) throws Exception {
    BigDecimal result = BigDecimal.ZERO;
    for (String kind : List.of("owned", "batches"))
      for (var row : store.all(kind))
        if (unit.equals(
            row.optString("unitId", row.optString("unit_id", row.optString("storage_unit_id")))))
          result = result.add(Json.kg(row));
    return result;
  }

  void capacity(JSONObject unit, JSONObject product, BigDecimal quantity) throws Exception {
    if (!unit.optBoolean("active", true)
        || !store.get(unit.getString("warehouseId")).optBoolean("active", true))
      throw new NativeFailure(409, "Warehouse/unit is inactive");
    StorageUnit model = unit(unit);
    if (!model.isCompatible(product(product)))
      throw new NativeFailure(409, "Configured storage is incompatible with this product");
    if (occupied(unit.getString("id")).add(quantity).compareTo(model.getCapacityKg()) > 0)
      throw new NativeFailure(409, "Storage capacity exceeded");
  }

  JSONObject latestRate(String unit) throws Exception {
    JSONObject selected = null;
    for (var row : store.all("rates"))
      if (unit.equals(row.optString("storage_unit_id", row.optString("storageUnitId")))
          && !Instant.parse(row.getString("effective_from")).isAfter(Instant.now())
          && (selected == null
              || row.getString("effective_from").compareTo(selected.getString("effective_from"))
                  > 0)) selected = row;
    if (selected == null) throw new NativeFailure(409, "No effective storage rate");
    return selected;
  }

  BigDecimal charge(JSONObject batch, BigDecimal quantity, Instant start, Instant end)
      throws Exception {
    JSONObject rate = store.get(batch.getString("rateId"));
    StorageRate model =
        new StorageRate(
            rate.getString("id"),
            batch.getString("unitId"),
            Instant.parse(rate.getString("effective_from")),
            BillingPeriod.valueOf(rate.getString("period")),
            BigDecimal.valueOf(rate.getLong("base_micros_per_kg"), 6),
            BigDecimal.valueOf(rate.getLong("energy_micros_per_kg"), 6),
            BigDecimal.valueOf(rate.getLong("ventilation_micros_per_kg"), 6));
    return new BillingService()
        .calculateCharge(unit(store.get(batch.getString("unitId"))), model, quantity, start, end);
  }

  BigDecimal accrued(JSONObject batch) throws Exception {
    if (Json.kg(batch).signum() == 0) return BigDecimal.ZERO;
    return charge(
        batch,
        Json.kg(batch),
        Instant.parse(batch.getString("billedUntil")),
        Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS));
  }
}
