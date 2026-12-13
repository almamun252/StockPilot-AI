package com.almamun252.stockpilotai;

import bd.edu.diu.stockpilot.domain.market.ProfitAnalysis;
import bd.edu.diu.stockpilot.domain.owned.OwnedStock;
import java.math.*;
import java.time.*;
import java.util.*;
import org.json.*;

final class WarehouseOperations {
  final LocalStore store;
  final DomainBridge domain;

  WarehouseOperations(LocalStore store, DomainBridge domain) {
    this.store = store;
    this.domain = domain;
  }

  private String owner(JSONObject row) {
    return row.optString("ownerId", row.optString("owner_id"));
  }

  void event(Access actor, JSONObject request, String from, String to, String reason)
      throws Exception {
    store.save(
        "request-events",
        Json.obj(
            "requestId",
            request.getString("id"),
            "fromStatus",
            from,
            "toStatus",
            to,
            "actorId",
            actor.id,
            "occurredAt",
            LocalStore.now(),
            "reason",
            reason),
        owner(request),
        request.getString("warehouseId"),
        request.getString("id"));
  }

  JSONObject submit(Access actor, JSONObject body) throws Exception {
    if (!Set.of("FARMER", "TRADER").contains(actor.role)) Access.deny();
    String product = Json.text(body, "productId"), warehouse = Json.text(body, "warehouseId");
    if (!store.kind(product).equals("products")
        || !store.get(product).optBoolean("active", true)
        || !store.kind(warehouse).equals("warehouses")
        || !store.get(warehouse).optBoolean("active", true))
      throw new NativeFailure(400, "Choose an active product and warehouse");
    BigDecimal quantity = Json.quantity(body, "quantityKg");
    if (actor.role.equals("FARMER")) {
      String date = Json.text(body, "harvestOn");
      if (LocalDate.parse(date).isAfter(LocalStore.today()))
        throw new NativeFailure(400, "Harvest date cannot be future");
    } else Json.text(body, "supplierLotReference");
    JSONObject row =
        Json.obj(
            "id",
            LocalStore.id(),
            "ownerId",
            actor.id,
            "owner_id",
            actor.id,
            "productId",
            product,
            "product_id",
            product,
            "warehouseId",
            warehouse,
            "warehouse_id",
            warehouse,
            "quantityKg",
            Json.string(quantity),
            "requested_grams",
            Json.grams(quantity),
            "harvestOn",
            body.opt("harvestOn"),
            "supplierLotReference",
            body.opt("supplierLotReference"),
            "status",
            "SUBMITTED",
            "submittedAt",
            LocalStore.now(),
            "notes",
            body.opt("notes"));
    store.save("storage-requests", row, actor.id, warehouse, null);
    event(actor, row, null, "SUBMITTED", "Request submitted");
    return row;
  }

  JSONObject inspect(Access actor, String id, JSONObject body) throws Exception {
    JSONObject row = actor.require(id);
    actor.operator(row.getString("warehouseId"));
    if (!Set.of("SUBMITTED", "APPROVED").contains(row.getString("status")))
      throw new NativeFailure(409, "Request cannot be inspected in current state");
    JSONObject booking=new NativeBooking(store,domain,this).plan(id);
    if (booking.length()>0 && !booking.optString("phase").equals("ARRIVED"))
      throw new NativeFailure(409,"Record product arrival before physical inspection");
    if (booking.length()>0 && row.optString("status").equals("APPROVED") && !booking.has("allocatedUnitId"))
      throw new NativeFailure(409,"Choose a storage unit before receiving");
    BigDecimal quantity = Json.quantity(body, "receivedKg");
    BigDecimal agreed=booking.length()==0?Json.quantity(row,"quantityKg"):NativeBooking.terms(booking.getJSONObject("terms")).quantity();
    if (body.optBoolean("accepted") && (quantity.compareTo(agreed)>0 || body.optString("condition").equals("SPOILED")))
      throw new NativeFailure(409,"Accepted goods must fit the agreed quantity and configured conditions");
    if (booking.length()>0 && body.optBoolean("accepted")) {
      var limits=domain.product(store.get(row.getString("productId"))).getRequirements();
      BigDecimal temperature=Json.decimal(body,"temperatureCelsius");
      if (temperature==null || temperature.compareTo(limits.getMinimumCelsius())<0 || temperature.compareTo(limits.getMaximumCelsius())>0)
        throw new NativeFailure(409,"Accepted goods must fit the agreed quantity and configured conditions");
    }
    String condition = Json.text(body, "condition");
    if (!Set.of("GOOD", "AT_RISK", "SPOILED").contains(condition))
      throw new NativeFailure(400, "Unknown inspection condition");
    JSONObject result =
        Json.obj(
            "id",
            LocalStore.id(),
            "requestId",
            id,
            "request_id",
            id,
            "inspectorId",
            actor.id,
            "receivedKg",
            Json.string(quantity),
            "condition",
            condition,
            "accepted",
            body.optBoolean("accepted"),
            "temperatureCelsius",
            Json.string(Json.decimal(body, "temperatureCelsius")),
            "notes",
            Json.text(body, "notes"),
            "stage",
            row.getString("status").equals("APPROVED") ? "RECEIVING" : "PRE_APPROVAL",
            "inspectedAt",
            LocalStore.now());
    if (booking.length()>0 && !body.optString("packagingCondition").isBlank())
      new NativeBooking(store,domain,this).event(id,actor.id,"PACKAGING_CHECKED",Json.obj("packagingCondition",body.getString("packagingCondition")));
    return store.save("inspections", result, owner(row), row.getString("warehouseId"), id);
  }

  List<JSONObject> inspections(String id) throws Exception {
    List<JSONObject> result = new ArrayList<>();
    for (var row : store.all("inspections"))
      if (id.equals(row.optString("requestId", row.optString("request_id")))) result.add(row);
    return result;
  }

  JSONObject decision(Access actor, String id, JSONObject body) throws Exception {
    JSONObject row = actor.require(id);
    actor.manager(row.getString("warehouseId"));
    if (!row.getString("status").equals("SUBMITTED"))
      throw new NativeFailure(409, "Only submitted requests can be decided");
    boolean approve = body.optBoolean("approve");
    var history = inspections(id);
    if (approve
        && (history.isEmpty()
            || !Json.flag(history.get(0), "accepted")
            || history.get(0).optString("condition").equals("SPOILED")))
      throw new NativeFailure(409, "An accepted physical inspection is required");
    String state = approve ? "APPROVED" : "REJECTED";
    row.put("status", state).put("decisionReason", Json.text(body, "reason"));
    store.update(row);
    event(actor, row, "SUBMITTED", state, body.getString("reason"));
    return row;
  }

  JSONObject cancel(Access actor, String id, JSONObject body) throws Exception {
    JSONObject row = actor.own(id);
    if (!Set.of("SUBMITTED", "APPROVED").contains(row.getString("status")))
      throw new NativeFailure(409, "Request cannot be cancelled");
    String previous = row.getString("status");
    row.put("status", "CANCELLED");
    store.update(row);
    event(actor, row, previous, "CANCELLED", Json.text(body, "reason"));
    return row;
  }

  JSONObject allocations(Access actor, String request) throws Exception {
    JSONObject row = actor.require(request);
    actor.operator(row.getString("warehouseId"));
    JSONObject plan=new NativeBooking(store,domain,this).plan(request);
    String type=plan.length()==0?"":plan.getJSONObject("terms").getString("storageType");
    var checks=inspections(request);
    BigDecimal quantity=checks.isEmpty()?Json.quantity(row,"quantityKg"):Json.quantity(checks.get(0),"receivedKg");
    List<JSONObject> eligible = new ArrayList<>();
    for (var unit : store.all("storage-units"))
      if (row.getString("warehouseId").equals(unit.optString("warehouseId"))
          && unit.optBoolean("active", true)
          && (type.isEmpty() || type.equals(unit.optString("storageType")))
          && domain
              .unit(unit)
              .isCompatible(domain.product(store.get(row.getString("productId"))))) {
        BigDecimal free =
            new BigDecimal(unit.getString("capacityKg"))
                .subtract(domain.occupied(unit.getString("id")));
        if (free.compareTo(quantity) >= 0)
          eligible.add(
              Json.obj("unitId", unit.getString("id"), "eligible", true, "availableCapacityKg", Json.string(free)));
      }
    return Json.obj(
        "eligible",
        Json.array(eligible),
        "items",Json.array(eligible),
        "suggestedUnitId",
        eligible.isEmpty() ? null : eligible.get(0).getString("unitId"));
  }

  JSONObject deposit(Access actor, JSONObject body) throws Exception {
    JSONObject request = actor.require(Json.text(body, "requestId"));
    String warehouse = request.getString("warehouseId");
    actor.operator(warehouse);
    if (!request.getString("status").equals("APPROVED")
        || !store.user(owner(request)).optString("status").equals("ACTIVE"))
      throw new NativeFailure(409, "Current approved request and active customer required");
    var inspections = inspections(request.getString("id"));
    if (inspections.isEmpty()
        || !inspections.get(0).optString("stage").equals("RECEIVING")
        || !Json.flag(inspections.get(0), "accepted")
        || inspections.get(0).optString("condition").equals("SPOILED"))
      throw new NativeFailure(409, "Accepted receiving inspection is required");
    BigDecimal quantity = Json.quantity(body, "acceptedKg"),
        cost = Json.money(body, "initialCostBdt");
    if (cost == null
        || new BigDecimal(inspections.get(0).getString("receivedKg")).compareTo(quantity) != 0)
      throw new NativeFailure(
          409, "Accepted quantity must match receiving evidence, with explicit lot cost");
    JSONObject unit = store.get(Json.text(body, "unitId"));
    if (!warehouse.equals(unit.optString("warehouseId"))) Access.deny();
    NativeBooking bookings=new NativeBooking(store,domain,this);
    JSONObject plan=bookings.plan(request.getString("id"));
    if (plan.length()>0 && !unit.getString("id").equals(plan.optString("allocatedUnitId")))
      throw new NativeFailure(409,"Deposit must use the selected storage unit");
    if (plan.length()>0 && !plan.getJSONObject("terms").getString("storageType").equals(unit.optString("storageType")))
      throw new NativeFailure(409,"Choose the agreed storage type");
    domain.capacity(unit, store.get(request.getString("productId")), quantity);
    String expiry = Json.text(body, "expiresOn");
    if (LocalDate.parse(expiry).isBefore(LocalStore.today()))
      throw new NativeFailure(400, "Expiry cannot precede receiving");
    var rate = domain.latestRate(unit.getString("id"));
    if (plan.has("sourceStockId")) cost=bookings.transfer(plan,request.getString("id"),actor.id,quantity);
    JSONObject batch =
        Json.obj(
            "id",
            LocalStore.id(),
            "requestId",
            request.getString("id"),
            "ownerId",
            owner(request),
            "productId",
            request.getString("productId"),
            "warehouseId",
            warehouse,
            "unitId",
            unit.getString("id"),
            "rateId",
            rate.getString("id"),
            "originalKg",
            Json.string(quantity),
            "remaining_grams",
            Json.grams(quantity),
            "remainingQuantityKg",
            Json.string(quantity),
            "initialCostBdt",
            Json.string(cost),
            "remainingCostBdt",
            Json.string(cost),
            "remainingStorageBdt",
            "0.00",
            "billedUntil",
            LocalStore.now(),
            "depositedAt",
            LocalStore.now(),
            "expiresOn",
            expiry,
            "version",
            0,
            "status",
            "ACTIVE");
    store.save("batches", batch, owner(request), warehouse, unit.getString("id"));
    request.put("status", "DEPOSITED");
    store.update(request);
    event(actor, request, "APPROVED", "DEPOSITED", "Physical receiving and deposit recorded");
    store.save(
        "stock-movements",
        Json.obj(
            "batchId",
            batch.getString("id"),
            "kind",
            "DEPOSIT",
            "quantityKg",
            Json.string(quantity),
            "occurredAt",
            LocalStore.now()),
        owner(request),
        warehouse,
        batch.getString("id"));
    bookings.stored(actor,plan,request.getString("id"),batch);
    return batch;
  }

  JSONObject quality(Access actor, String batch, JSONObject body) throws Exception {
    JSONObject row = actor.require(batch);
    actor.operator(row.getString("warehouseId"));
    String condition = Json.text(body, "condition");
    if (!Set.of("GOOD", "AT_RISK", "SPOILED").contains(condition))
      throw new NativeFailure(400, "Unknown condition");
    BigDecimal damage = Json.decimal(body, "observedDamagedKg");
    if (damage == null || damage.signum() < 0 || damage.compareTo(Json.kg(row)) > 0)
      throw new NativeFailure(400, "Invalid observed damaged quantity");
    JSONObject result =
        Json.obj(
            "batchId",
            batch,
            "batch_id",
            batch,
            "condition",
            condition,
            "temperatureCelsius",
            Json.string(Json.decimal(body, "temperatureCelsius")),
            "remainingShelfDays",
            body.optInt("remainingShelfDays"),
            "reviewOn",
            body.opt("reviewOn"),
            "observedDamagedKg",
            Json.string(damage),
            "notes",
            Json.text(body, "notes"),
            "inspectedAt",
            LocalStore.now());
    row.put("version", row.optInt("version") + 1);
    store.update(row);
    return store.save(
        "quality", result, row.getString("ownerId"), row.getString("warehouseId"), batch);
  }

  boolean saleBlocked(JSONObject batch) throws Exception {
    if (LocalDate.parse(batch.getString("expiresOn")).isBefore(LocalStore.today())) return true;
    for (var quality : store.all("quality"))
      if (batch.getString("id").equals(quality.optString("batchId", quality.optString("batch_id"))))
        return quality.optString("condition").equals("SPOILED");
    return true;
  }

  JSONObject withdrawal(Access actor, JSONObject body) throws Exception {
    JSONObject batch = actor.own(Json.text(body, "batchId"));
    BigDecimal quantity = Json.quantity(body, "quantityKg");
    if (quantity.compareTo(Json.kg(batch)) > 0)
      throw new NativeFailure(409, "Requested quantity exceeds remaining stock");
    return store.save(
        "withdrawals",
        Json.obj(
            "id",
            LocalStore.id(),
            "batch_id",
            batch.getString("id"),
            "batchId",
            batch.getString("id"),
            "ownerId",
            actor.id,
            "warehouseId",
            batch.getString("warehouseId"),
            "quantityKg",
            Json.string(quantity),
            "quantity_grams",
            Json.grams(quantity),
            "status",
            "SUBMITTED",
            "requestedAt",
            LocalStore.now()),
        actor.id,
        batch.getString("warehouseId"),
        batch.getString("id"));
  }

  JSONObject withdrawalDecision(Access actor, String id, String action) throws Exception {
    JSONObject row = actor.require(id), batch = store.get(row.getString("batch_id"));
    if (action.equals("cancel")) actor.own(id);
    else actor.manager(batch.getString("warehouseId"));
    if (!Set.of("SUBMITTED", "APPROVED").contains(row.getString("status"))
        || action.equals("approve") && !row.getString("status").equals("SUBMITTED"))
      throw new NativeFailure(409, "Invalid withdrawal transition");
    if (action.equals("approve")
        && new BigDecimal(row.getString("quantityKg")).compareTo(Json.kg(batch)) > 0)
      throw new NativeFailure(409, "Stock changed; review quantity");
    row.put(
        "status",
        action.equals("approve") ? "APPROVED" : action.equals("cancel") ? "CANCELLED" : "REJECTED");
    store.update(row);
    return row;
  }

  JSONObject invoice(
      Access actor,
      String warehouse,
      String owner,
      BigDecimal amount,
      String description,
      String batch)
      throws Exception {
    JSONObject invoice =
        store.save(
            "invoices",
            Json.obj(
                "id",
                LocalStore.id(),
                "ownerId",
                owner,
                "owner_id",
                owner,
                "warehouseId",
                warehouse,
                "warehouse_id",
                warehouse,
                "status",
                "ISSUED",
                "currency",
                "BDT",
                "issuedAt",
                LocalStore.now(),
                "createdAt",
                LocalStore.now()),
            owner,
            warehouse,
            null);
    store.save(
        "invoice-items",
        Json.obj(
            "invoiceId",
            invoice.getString("id"),
            "description",
            description,
            "kind",
            "STORAGE",
            "batchId",
            batch,
            "amountBdt",
            Json.string(amount),
            "amount_paisa",
            Json.paisa(amount)),
        owner,
        warehouse,
        invoice.getString("id"));
    return invoice;
  }

  BigDecimal closeBilling(Access actor, JSONObject batch) throws Exception {
    BigDecimal charge = domain.accrued(batch);
    if (charge.signum() > 0)
      invoice(
          actor,
          batch.getString("warehouseId"),
          batch.getString("ownerId"),
          charge,
          "Elapsed storage before stock mutation",
          batch.getString("id"));
    BigDecimal pool = new BigDecimal(batch.optString("remainingStorageBdt", "0.00")).add(charge);
    batch.put("remainingStorageBdt", Json.string(pool)).put("billedUntil", LocalStore.now());
    return pool;
  }

  JSONObject release(Access actor, String id, JSONObject body, long version) throws Exception {
    JSONObject request = actor.require(id), batch = store.get(request.getString("batch_id"));
    actor.operator(batch.getString("warehouseId"));
    if (!request.getString("status").equals("APPROVED"))
      throw new NativeFailure(409, "Withdrawal must be approved");
    if (version != batch.optLong("version"))
      throw new NativeFailure(412, "Stock changed; refresh before release");
    BigDecimal quantity = Json.quantity(body, "quantityKg");
    if (quantity.compareTo(new BigDecimal(request.getString("quantityKg"))) != 0)
      throw new NativeFailure(409, "Release must match approved quantity");
    OwnedStock cost =
        new OwnedStock(Json.kg(batch), new BigDecimal(batch.getString("remainingCostBdt")));
    BigDecimal initial = cost.sell(quantity), pool = closeBilling(actor, batch);
    OwnedStock storage = new OwnedStock(Json.kg(batch), pool);
    BigDecimal storageCost = storage.sell(quantity);
    JSONObject result =
        store.save(
            "releases",
            Json.obj(
                "id",
                LocalStore.id(),
                "batch_id",
                batch.getString("id"),
                "batchId",
                batch.getString("id"),
                "withdrawalId",
                id,
                "quantityKg",
                Json.string(quantity),
                "quantity_grams",
                Json.grams(quantity),
                "initial_cost_paisa",
                Json.paisa(initial),
                "storage_cost_paisa",
                Json.paisa(storageCost),
                "initialCostBdt",
                Json.string(initial),
                "storageCostBdt",
                Json.string(storageCost),
                "releasedAt",
                LocalStore.now()),
            batch.getString("ownerId"),
            batch.getString("warehouseId"),
            batch.getString("id"));
    batch
        .put("remaining_grams", cost.getRemainingKg().movePointRight(3).longValueExact())
        .put("remainingQuantityKg", Json.string(cost.getRemainingKg()))
        .put("remainingCostBdt", Json.string(cost.getRemainingCost()))
        .put("remainingStorageBdt", Json.string(storage.getRemainingCost()))
        .put("version", batch.optInt("version") + 1)
        .put("status", cost.getRemainingKg().signum() == 0 ? "EMPTY" : "ACTIVE");
    store.update(batch);
    request.put("status", "RELEASED");
    store.update(request);
    store.save(
        "stock-movements",
        Json.obj(
            "batchId",
            batch.getString("id"),
            "kind",
            "RELEASE",
            "quantityKg",
            Json.string(quantity),
            "occurredAt",
            LocalStore.now()),
        batch.getString("ownerId"),
        batch.getString("warehouseId"),
        batch.getString("id"));
    return result;
  }

  JSONObject sellRelease(Access actor, JSONObject body) throws Exception {
    JSONObject release = actor.own(Json.text(body, "releaseId")),
        batch = store.get(release.optString("batchId", release.optString("batch_id")));
    if (saleBlocked(batch)) throw new NativeFailure(409, "Current quality evidence prevents sale");
    BigDecimal
        remaining =
            release.has("quantityKg")
                ? new BigDecimal(release.getString("quantityKg"))
                : BigDecimal.valueOf(release.getLong("quantity_grams"), 3),
        cost = Json.paisa(release, "initial_cost_paisa"),
        storage = Json.paisa(release, "storage_cost_paisa");
    for (var sale : store.all("sales"))
      if (release
          .getString("id")
          .equals(sale.optString("releaseId", sale.optString("release_id")))) {
        remaining =
            remaining.subtract(
                sale.has("quantityKg")
                    ? new BigDecimal(sale.getString("quantityKg"))
                    : BigDecimal.valueOf(sale.getLong("quantity_grams"), 3));
        cost = cost.subtract(Json.paisa(sale, "initial_cost_paisa"));
        storage = storage.subtract(Json.paisa(sale, "storage_cost_paisa"));
      }
    BigDecimal quantity = Json.quantity(body, "quantityKg"),
        revenue = Json.money(body, "revenueBdt"),
        transport = Json.money(body, "transportBdt"),
        other = Json.money(body, "otherCostBdt");
    if (revenue == null || transport == null || other == null)
      throw new NativeFailure(400, "Record actual revenue and explicit sale expenses");
    BigDecimal initial = new OwnedStock(remaining, cost).sell(quantity),
        storageCost = new OwnedStock(remaining, storage).sell(quantity);
    BigDecimal profit =
        new ProfitAnalysis(
                revenue,
                initial,
                storageCost,
                transport,
                other,
                "Released-stock sale; no inventory deduction twice")
            .getNetProfit();
    for (var item : store.all("invoice-items"))
      if ("HANDLING".equals(item.optString("kind")) && actor.canRead(item.getString("id"))) {
        profit = null;
        break;
      }
    return store.save(
        "sales",
        Json.obj(
            "id",
            LocalStore.id(),
            "releaseId",
            release.getString("id"),
            "release_id",
            release.getString("id"),
            "quantityKg",
            Json.string(quantity),
            "quantity_grams",
            Json.grams(quantity),
            "revenueBdt",
            Json.string(revenue),
            "revenue_paisa",
            Json.paisa(revenue),
            "initial_cost_paisa",
            Json.paisa(initial),
            "storage_cost_paisa",
            Json.paisa(storageCost),
            "transport_paisa",
            Json.paisa(transport),
            "other_cost_paisa",
            Json.paisa(other),
            "profitBdt",
            Json.string(profit),
            "profit_paisa",
            profit == null ? null : profit.movePointRight(2).longValueExact(),
            "soldAt",
            body.optString("soldAt", LocalStore.now()),
            "buyerReference",
            body.opt("buyerReference")),
        actor.id,
        batch.getString("warehouseId"),
        release.getString("id"));
  }

  JSONObject pay(Access actor, String invoice, JSONObject body) throws Exception {
    JSONObject row = actor.require(invoice);
    actor.manager(row.getString("warehouseId"));
    if (!row.getString("status").equals("ISSUED"))
      throw new NativeFailure(409, "Only issued invoices accept payment");
    BigDecimal total = BigDecimal.ZERO, paid = BigDecimal.ZERO;
    for (var item : store.all("invoice-items"))
      if (invoice.equals(item.optString("invoiceId", item.optString("invoice_id"))))
        total = total.add(new BigDecimal(item.getString("amountBdt")));
    for (var receipt : store.all("payments")) {
      if (receipt
          .optString("receiptReference", receipt.optString("receipt_reference"))
          .equals(body.optString("receiptReference")))
        throw new NativeFailure(409, "Receipt reference already recorded");
      if (invoice.equals(receipt.optString("invoiceId", receipt.optString("invoice_id"))))
        paid = paid.add(new BigDecimal(receipt.getString("amountBdt")));
    }
    BigDecimal amount = Json.money(body, "amountBdt");
    if (amount == null || amount.signum() <= 0 || paid.add(amount).compareTo(total) > 0)
      throw new NativeFailure(400, "Payment exceeds outstanding invoice amount");
    return store.save(
        "payments",
        Json.obj(
            "invoiceId",
            invoice,
            "amountBdt",
            Json.string(amount),
            "amount_paisa",
            Json.paisa(amount),
            "receiptReference",
            Json.text(body, "receiptReference"),
            "paidAt",
            LocalStore.now()),
        row.getString("ownerId"),
        row.getString("warehouseId"),
        invoice);
  }
}
