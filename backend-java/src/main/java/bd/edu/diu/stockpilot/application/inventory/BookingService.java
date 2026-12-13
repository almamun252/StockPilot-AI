package bd.edu.diu.stockpilot.application.inventory;

import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.application.inventory.InventoryData.Request;
import bd.edu.diu.stockpilot.application.operations.RecordedOperations;
import bd.edu.diu.stockpilot.domain.billing.StorageRate;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.repository.*;
import bd.edu.diu.stockpilot.service.BookingTerms;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.transaction.support.TransactionTemplate;

/** Coordinates booked intent without granting any capacity or physical stock rights. */
public final class BookingService {
  private final AccountService accounts;
  private final CatalogRepository catalog;
  private final OwnedStorageRepository owned;
  private final BookingLedger ledger;
  private final IntakeService intake;
  private final InventoryRepository inventory;
  private final RecordedOperations operations;
  private final StorageOperationsRepository notifications;
  private final TransactionTemplate transactions;
  private final Clock clock;

  public BookingService(
      AccountService accounts,
      CatalogRepository catalog,
      OwnedStorageRepository owned,
      BookingLedger ledger,
      IntakeService intake,
      InventoryRepository inventory,
      RecordedOperations operations,
      StorageOperationsRepository notifications,
      TransactionTemplate transactions,
      Clock clock) {
    this.accounts = accounts;
    this.catalog = catalog;
    this.owned = owned;
    this.ledger = ledger;
    this.intake = intake;
    this.inventory = inventory;
    this.operations = operations;
    this.notifications = notifications;
    this.transactions = transactions;
    this.clock = clock;
  }

  private LocalDate today() {
    return LocalDate.now(clock.withZone(BookingTerms.DHAKA));
  }

  private static String text(Object value) {
    return value == null ? "" : value.toString();
  }

  private static void conflict(String message) {
    throw new AccountException(AccountException.Kind.CONFLICT, message);
  }

  private static void deny() {
    throw new AccountException(AccountException.Kind.FORBIDDEN, "Operation is not permitted");
  }

  private static String bounded(Object value, int length) {
    String result = text(value).strip();
    if (result.length() > length)
      throw new IllegalArgumentException("Booking notes or packaging description is too long");
    return result;
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> fields(Object value) {
    if (value instanceof Map<?, ?>) return (Map<String, Object>) value;
    throw new IllegalArgumentException("Booking details are required");
  }

  private void customer(String actor) {
    Role role = accounts.requireActive(actor).getUser().getRole();
    if (role != Role.FARMER && role != Role.TRADER) deny();
  }

  private void operator(String actor, Request record, boolean managerOnly) {
    Role role = accounts.requireActive(actor).getUser().getRole();
    if ((!catalog.assigned(record.getWarehouseId(), actor))
        || (role != Role.WAREHOUSE_MANAGER && (managerOnly || role != Role.WAREHOUSE_STAFF)))
      deny();
    if (!catalog.warehouse(record.getWarehouseId()).isActive()) conflict("Warehouse is inactive");
  }

  public List<Map<String, Object>> options(
      String actor,
      String productId,
      String warehouseId,
      BigDecimal quantity,
      LocalDate arrival,
      int days) {
    accounts.requireActive(actor);
    return transactions.execute(
        tx -> quoteOptions(productId, warehouseId, quantity, arrival, days));
  }

  private List<Map<String, Object>> quoteOptions(
      String productId, String warehouseId, BigDecimal quantity, LocalDate arrival, int days) {
    var product = catalog.product(productId);
    var warehouse = catalog.warehouse(warehouseId);
    List<Map<String, Object>> quotes = new ArrayList<>();
    if (!product.isActive()
        || !catalog.category(product.getDomain().getCategory().getId()).isActive()
        || !warehouse.isActive()) return quotes;
    for (var unit : warehouse.getDomain().getUnits()) {
      var configured = catalog.unit(unit.getId());
      if (!configured.isActive() || !unit.isCompatible(product.getDomain())) continue;
      var terms = new BookingTerms(quantity, arrival, days, unit.getStorageType());
      BigDecimal available = unit.getCapacityKg().subtract(configured.getOccupiedKg());
      StorageRate rate = null;
      Instant starts = arrival.atStartOfDay(BookingTerms.DHAKA).toInstant();
      for (StorageRate candidate : catalog.rates(unit.getId())) {
        if (!candidate.getEffectiveFrom().isAfter(starts)
            && (rate == null || candidate.getEffectiveFrom().isAfter(rate.getEffectiveFrom())))
          rate = candidate;
      }
      Map<String, Object> quote = new LinkedHashMap<>();
      if (rate != null) quote.putAll(terms.quote(unit, rate, available));
      quote.put("unitId", unit.getId());
      quote.put("unitName", configured.getCode());
      quote.put("storageType", unit.getStorageType().name());
      quote.put("availableKg", available.toPlainString());
      quote.put("canFit", available.compareTo(quantity) >= 0);
      quotes.add(quote);
    }
    quotes.sort(Comparator.comparing(item -> text(item.get("unitName"))));
    return quotes;
  }

  private Map<String, Object> quote(
      String product, String warehouse, BookingTerms terms, Object unitId) {
    for (var option :
        quoteOptions(product, warehouse, terms.quantity(), terms.arrival(), terms.days())) {
      if (terms.type().name().equals(option.get("storageType"))
          && Boolean.TRUE.equals(option.get("canFit"))
          && (text(unitId).isEmpty() || text(unitId).equals(option.get("unitId")))) return option;
    }
    conflict("No compatible storage unit has enough available space");
    return Map.of();
  }

  private Map<String, Object> source(
      String actor, String stock, String product, BigDecimal quantity, String excluding) {
    var row = owned.stock(stock);
    if (!actor.equals(row.get("owner_id"))
        || !product.equals(row.get("product_id"))
        || row.get("location_id") == null) deny();
    long remaining = ((Number) row.get("remaining_grams")).longValue();
    if (quantity.movePointRight(3).longValueExact()
        > remaining - ledger.committedGrams(stock, excluding)) {
      conflict("Requested transfer exceeds available personal stock");
    }
    return row;
  }

  public Map<String, Object> submit(String actor, Map<String, Object> body, String key) {
    BookingTerms terms = BookingTerms.read(body);
    String product = text(body.get("productId")), warehouse = text(body.get("warehouseId"));
    String stockId = text(body.get("sourceStockId"));
    String id =
        operations.execute(
            actor,
            "BOOKING_SUBMIT",
            key,
            () -> customer(actor),
            () -> {
              terms.validateArrival(today());
              Map<String, Object> quoted = quote(product, warehouse, terms, body.get("unitId"));
              Map<String, Object> stock =
                  stockId.isEmpty()
                      ? Map.of()
                      : source(actor, stockId, product, terms.quantity(), null);
              String harvest =
                  text(stock.isEmpty() ? body.get("harvestOn") : stock.get("origin_on"));
              if (harvest.isEmpty() && "OWN_HARVEST".equals(stock.get("origin")))
                harvest = text(body.get("harvestOn"));
              boolean ownProduce =
                  stock.isEmpty()
                      ? Boolean.TRUE.equals(body.get("ownProduce"))
                      : "OWN_HARVEST".equals(stock.get("origin"));
              String supplier =
                  stock.isEmpty()
                      ? bounded(body.get("supplierLotReference"), 120)
                      : "Registered personal stock";
              var request =
                  intake.submit(
                      actor,
                      product,
                      warehouse,
                      terms.quantity(),
                      harvest.isEmpty() ? null : LocalDate.parse(harvest),
                      ownProduce,
                      supplier.isBlank() ? null : supplier,
                      terms.type(),
                      null,
                      terms.days(),
                      bounded(body.get("notes"), 1000),
                      key);
              Map<String, Object> plan = new LinkedHashMap<>();
              plan.put("terms", terms.details());
              plan.put("quote", quoted);
              plan.put("packaging", bounded(body.get("packaging"), 200));
              String condition = bounded(body.get("declaredCondition"), 80);
              if (!stock.isEmpty() && condition.isEmpty()) {
                var observations = owned.history(stockId, "conditions");
                if (!observations.isEmpty()) condition = text(observations.get(0).get("condition"));
              }
              plan.put("declaredCondition", condition);
              if (!stock.isEmpty())
                plan.put("costsComplete", ((Number) stock.get("costs_complete")).intValue() == 1);
              ledger.save(
                  request.getId(),
                  stockId.isEmpty() ? null : stockId,
                  grams(terms.quantity()),
                  "SUBMITTED",
                  plan);
              ledger.event(request.getId(), actor, "BOOKING_SUBMITTED", clock.instant(), plan);
              return request.getId();
            },
            new TreeMap<>(body));
    return detail(actor, id);
  }

  private long grams(BigDecimal quantity) {
    return quantity.movePointRight(3).longValueExact();
  }

  public Map<String, Object> detail(String actor, String id) {
    return transactions.execute(
        tx -> {
          Request request = intake.request(actor, id);
          Map<String, Object> plan = ledger.plan(id);
          plan.put("id", id);
          plan.put("status", request.getStatus().name());
          plan.put("warehouseId", request.getWarehouseId());
          plan.put("productId", request.getProductId());
          plan.put("ownerId", request.getOwnerId());
          if (plan.containsKey("phase")) {
            plan.put("history", ledger.history(id));
            if (plan.get("batchId") instanceof String batchId) {
              var batch = inventory.batch(batchId);
              plan.put("remainingQuantityKg", batch.getRemainingKg().toPlainString());
            }
            remind(request, plan);
          }
          return plan;
        });
  }

  public void refreshReminders(String actor) {
    Role role = accounts.requireActive(actor).getUser().getRole();
    if (role != Role.FARMER && role != Role.TRADER) return;
    transactions.executeWithoutResult(
        tx -> {
          for (String id : ledger.activeForOwner(actor))
            remind(intake.request(actor, id), ledger.plan(id));
        });
  }

  private void remind(Request r, Map<String, Object> plan) {
    String marker = "";
    LocalDate due = null;
    String batch = (String) plan.get("batchId");
    if ("CONSENTED".equals(plan.get("phase")) && r.getStatus() == RequestStatus.SUBMITTED) {
      due = BookingTerms.read(fields(plan.get("terms"))).arrival();
      if (!due.isBefore(today()) && !due.isAfter(today().plusDays(2)))
        marker = "BOOKING_ARRIVAL_DUE";
    } else if (batch != null && inventory.batch(batch).getRemainingKg().signum() > 0) {
      due = LocalDate.parse(text(plan.get("collectionOn")));
      if (due.isBefore(today())) marker = "BOOKING_COLLECTION_OVERDUE";
      else if (!due.isAfter(today().plusDays(3))) marker = "BOOKING_COLLECTION_DUE";
    }
    if (!marker.isEmpty())
      notifications.notifyOnce(
          r.getOwnerId(),
          batch,
          "SYSTEM",
          marker,
          r.getId(),
          r.getId() + ":" + marker + ":" + due,
          marker,
          clock.instant());
  }

  public Map<String, Object> action(
      String actor, String id, String action, Map<String, Object> body, String key) {
    operations.execute(
        actor,
        "BOOKING_" + action.toUpperCase(Locale.ROOT),
        key,
        () -> {
          Request record = intake.request(actor, id);
          switch (action) {
            case "accept", "decline", "extend", "accept-extension", "decline-extension" -> {
              customer(actor);
              if (!actor.equals(record.getOwnerId())) deny();
            }
            case "arrive", "allocate" -> operator(actor, record, false);
            case "consent",
                "propose",
                "approve-extension",
                "reject-extension",
                "revise-extension" ->
                operator(actor, record, true);
            default -> throw new IllegalArgumentException("Unknown booking action");
          }
        },
        () -> apply(actor, id, action, body, key),
        id,
        new TreeMap<>(body));
    return detail(actor, id);
  }

  private String apply(
      String actor, String id, String action, Map<String, Object> body, String key) {
    Request r = intake.request(actor, id);
    Map<String, Object> plan = ledger.plan(id);
    if (plan.isEmpty()) conflict("Booking details are unavailable for this legacy request");
    String phase = text(plan.get("phase"));
    String source = (String) plan.get("sourceStockId");
    BookingTerms terms = BookingTerms.read(fields(plan.get("terms")));
    Map<String, Object> event = new LinkedHashMap<>();
    if (action.endsWith("extension") || action.equals("extend")) {
      extension(r, plan, action, body, event);
    } else if ("allocate".equals(action)) {
      if (r.getStatus() != RequestStatus.APPROVED)
        conflict("Final approval is required before assigning a storage unit");
      require(phase, "ARRIVED");
      String unit = text(body.get("unitId"));
      Object options = intake.allocations(actor, id).get("items");
      boolean eligible = false;
      for (Object item : (List<?>) options) {
        var option = fields(item);
        if (unit.equals(option.get("unitId")) && Boolean.TRUE.equals(option.get("eligible")))
          eligible = true;
      }
      if (!eligible) conflict("Storage unit no longer has enough compatible space");
      plan.put("allocatedUnitId", unit);
      event.put("unitId", unit);
    } else {
      if (r.getStatus() != RequestStatus.SUBMITTED) conflict("Booking can no longer be changed");
      switch (action) {
        case "consent" -> {
          require(phase, "SUBMITTED");
          quote(r.getProductId(), r.getWarehouseId(), terms, null);
          phase = "CONSENTED";
        }
        case "propose" -> {
          require(phase, "SUBMITTED", "PROPOSED", "CONSENTED");
          BookingTerms proposal = BookingTerms.read(body);
          proposal.validateArrival(today());
          if (proposal.quantity().compareTo(r.getQuantityKg()) > 0)
            conflict("Proposed quantity exceeds the original request");
          if (source != null)
            source(r.getOwnerId(), source, r.getProductId(), proposal.quantity(), id);
          event.put("terms", proposal.details());
          event.put(
              "quote", quote(r.getProductId(), r.getWarehouseId(), proposal, body.get("unitId")));
          plan.put("proposal", new LinkedHashMap<>(event));
          phase = "PROPOSED";
        }
        case "accept" -> {
          require(phase, "PROPOSED");
          var proposal = fields(plan.get("proposal"));
          terms = BookingTerms.read(fields(proposal.get("terms")));
          terms.validateArrival(today());
          quote(r.getProductId(), r.getWarehouseId(), terms, null);
          if (source != null)
            source(r.getOwnerId(), source, r.getProductId(), terms.quantity(), id);
          plan.putAll(proposal);
          plan.remove("proposal");
          phase = "CONSENTED";
        }
        case "decline" -> {
          require(phase, "PROPOSED");
          intake.cancel(actor, id, "Customer declined the revised booking", key);
        }
        case "arrive" -> {
          require(phase, "CONSENTED");
          plan.put("arrivedAt", clock.instant().toString());
          phase = "ARRIVED";
        }
        default -> throw new IllegalArgumentException("Unknown booking action");
      }
    }
    event.put("phase", phase);
    ledger.save(id, source, grams(terms.quantity()), phase, plan);
    ledger.event(id, actor, action.toUpperCase(Locale.ROOT), clock.instant(), event);
    return id;
  }

  private void extension(
      Request request,
      Map<String, Object> plan,
      String action,
      Map<String, Object> body,
      Map<String, Object> event) {
    require(text(plan.get("phase")), "STORED");
    var batch = inventory.batch(text(plan.get("batchId")));
    if (batch.getRemainingKg().signum() <= 0) conflict("There is no remaining stock to extend");
    Map<String, Object> prior =
        plan.get("extension") instanceof Map<?, ?> ? fields(plan.get("extension")) : Map.of();
    String state = text(prior.get("status"));
    if (action.equals("extend") && Set.of("REQUESTED", "PROPOSED").contains(state))
      conflict("An extension is already awaiting a decision");
    if (Set.of("approve-extension", "reject-extension", "revise-extension").contains(action))
      require(state, "REQUESTED");
    if (Set.of("accept-extension", "decline-extension").contains(action))
      require(state, "PROPOSED");
    int days =
        BookingTerms.extensionDays(
            Set.of("extend", "revise-extension").contains(action)
                ? body.get("additionalDays")
                : prior.get("additionalDays"));
    LocalDate collection = LocalDate.parse(text(plan.get("collectionOn")));
    var unit = catalog.unit(batch.getUnitId()).getDomain();
    var terms = new BookingTerms(batch.getRemainingKg(), collection, days, unit.getStorageType());
    StorageRate rate = null;
    for (var entry : catalog.rates(unit.getId()))
      if (entry.getId().equals(batch.getRateId())) rate = entry;
    if (rate == null) throw new IllegalStateException("Pinned deposit rate missing");
    event.put("additionalDays", days);
    event.put("collectionOn", terms.collection().toString());
    event.put("quote", terms.quote(unit, rate, BigDecimal.ZERO));
    String next =
        switch (action) {
          case "extend" -> "REQUESTED";
          case "revise-extension" -> "PROPOSED";
          case "approve-extension", "accept-extension" -> "APPROVED";
          default -> "DECLINED";
        };
    event.put("status", next);
    if (!bounded(body.get("reason"), 254).isEmpty())
      event.put("reason", bounded(body.get("reason"), 254));
    plan.put("extension", new LinkedHashMap<>(event));
    if (next.equals("APPROVED")) plan.put("collectionOn", terms.collection().toString());
    if (!next.equals("REQUESTED"))
      notifications.notifyOnce(
          request.getOwnerId(),
          batch.getId(),
          "SYSTEM",
          "BOOKING_EXTENSION_" + next,
          request.getId(),
          request.getId() + ":extension:" + clock.instant(),
          "BOOKING_EXTENSION_" + next,
          clock.instant());
  }

  private static void require(String current, String... permitted) {
    if (!List.of(permitted).contains(current))
      conflict("Action is unavailable in the current booking stage");
  }
}
