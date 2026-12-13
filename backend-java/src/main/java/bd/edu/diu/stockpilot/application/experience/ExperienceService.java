package bd.edu.diu.stockpilot.application.experience;

import bd.edu.diu.stockpilot.application.account.AccountException;
import bd.edu.diu.stockpilot.application.account.AccountService;
import bd.edu.diu.stockpilot.application.operations.BillingApplicationService;
import bd.edu.diu.stockpilot.application.operations.WithdrawalSalesService;
import bd.edu.diu.stockpilot.application.owned.OwnedInventoryService;
import bd.edu.diu.stockpilot.service.AccountsViewService;
import bd.edu.diu.stockpilot.service.SaleReviewService;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Coordinates fresh ownership checks before exposing a sale estimate. Existing mutations stay
 * authoritative.
 */
@Service
public final class ExperienceService {
  private final OwnedInventoryService inventory;
  private final WithdrawalSalesService sales;
  private final AccountService accounts;
  private final TransactionTemplate transactions;
  private final BillingApplicationService billing;
  private final bd.edu.diu.stockpilot.repository.OwnedStorageRepository repository;
  private final bd.edu.diu.stockpilot.application.inventory.IntakeService intake;
  private final bd.edu.diu.stockpilot.repository.MarketRepository marketRepository;
  private final bd.edu.diu.stockpilot.repository.CatalogRepository catalog;
  private final java.time.Clock clock;
  private final SaleReviewService reviews = new SaleReviewService();

  public ExperienceService(
      OwnedInventoryService inventory,
      WithdrawalSalesService sales,
      AccountService accounts,
      TransactionTemplate transactions,
      BillingApplicationService billing,
      bd.edu.diu.stockpilot.repository.OwnedStorageRepository repository,
      bd.edu.diu.stockpilot.application.inventory.IntakeService intake,
      bd.edu.diu.stockpilot.repository.MarketRepository marketRepository,
      bd.edu.diu.stockpilot.repository.CatalogRepository catalog,
      java.time.Clock clock) {
    this.marketRepository = marketRepository;
    this.catalog = catalog;
    this.clock = clock;
    this.repository = repository;
    this.intake = intake;
    this.billing = billing;
    this.inventory = inventory;
    this.sales = sales;
    this.accounts = accounts;
    this.transactions = transactions;
  }

  private BigDecimal decimal(Map<String, Object> body, String name) {
    Object value = body.get(name);
    return value == null || value.toString().isBlank() ? null : new BigDecimal(value.toString());
  }

  private BigDecimal money(Map<String, Object> row, String field) {
    Object value = row.get(field);
    return value == null ? BigDecimal.ZERO : new BigDecimal(value.toString()).movePointLeft(2);
  }

  public Map<String,Object> registrationCosts(String actor,Map<String,Object> body) {
    accounts.requireActive(actor);
    return bd.edu.diu.stockpilot.service.RegistrationCosts.preview(body);
  }

  public Map<String, Object> cost(String actor, Map<String, Object> body) {
    accounts.requireActive(actor);
    return reviews.cost(decimal(body, "quantityKg"), decimal(body, "priceBdtPerKg"));
  }

  @SuppressWarnings("unchecked")
  public Map<String, Object> review(String actor, Map<String, Object> body) {
    return transactions.execute(
        status -> {
          accounts.requireActive(actor);
          String id = Checks.id(Objects.toString(body.get("id"), ""));
          BigDecimal available, cost, storage = BigDecimal.ZERO;
          boolean complete;
          boolean released = "RELEASE".equals(body.get("context"));
          if (released) {
            var release = sales.release(actor, id);
            if (!actor.equals(release.get("owner_id")))
              throw new AccountException(
                  AccountException.Kind.FORBIDDEN, "Only the product owner can review its sale");
            available = new BigDecimal(release.get("eligibleUnsoldKg").toString());
            cost = new BigDecimal(release.get("initialCostBdt").toString());
            storage = new BigDecimal(release.get("storageCostBdt").toString());
            complete = true;
            for (var sale : (List<Map<String, Object>>) release.get("sales")) {
              cost = cost.subtract(new BigDecimal(sale.get("initialCostBdt").toString()));
              storage = storage.subtract(new BigDecimal(sale.get("storageCostBdt").toString()));
              if (sale.get("realizedProfitBdt") == null) complete = false;
            }
            // Unallocated warehouse fees must not be presented as a complete profit figure.
            if (sales.summary(actor, null).get("realizedProfitBdt") == null) complete = false;
          } else {
            if (!"OWNED".equals(body.get("context")))
              throw new IllegalArgumentException("Unknown sale context");
            var row = inventory.requireStock(actor, id);
            if (row.get("unit_id") != null)
              inventory.requireWarehouse(actor, row.get("warehouse_id").toString());
            available = new BigDecimal(row.get("remaining_grams").toString()).movePointLeft(3);
            cost = money(row, "remaining_cost_paisa");
            complete = "1".equals(row.get("costs_complete").toString());
            var detail = inventory.detail(actor, id);
            var conditions = (List<Map<String, Object>>) detail.get("conditions");
            if (!conditions.isEmpty()
                && Set.of("SPOILAGE", "UNUSUAL_SMELL", "PESTS")
                    .contains(Objects.toString(conditions.get(0).get("condition"))))
              throw new IllegalArgumentException(
                  "Reported condition prevents sale; update the physical assessment");
          }
          return reviews.review(
              available,
              cost,
              storage,
              complete,
              decimal(body, "quantityKg"),
              decimal(body, "priceBdtPerKg"),
              decimal(body, "transportBdt"),
              decimal(body, "handlingBdt"),
              decimal(body, "otherBdt"),
              released);
        });
  }

  public Map<String, Object> accounts(String actor, String from, String to) {
    return transactions.execute(
        status -> {
          inventory.eligible(actor);
          List<Map<String, Object>> owned = new ArrayList<>(),
              recorded = new ArrayList<>(),
              invoices = new ArrayList<>();
          for (int page = 0; ; page++) {
            var rows = inventory.stocks(actor, page);
            for (var row : rows) {
              String id = row.get("id").toString();
              var detail = inventory.detail(actor, id);
              detail.put("sales", repository.ledgerHistory(id, "sales"));
              detail.put("expenses", repository.ledgerHistory(id, "expenses"));
              owned.add(detail);
            }
            if (rows.size() < 20) break;
          }
          var role = accounts.requireActive(actor).getUser().getRole();
          if (role == bd.edu.diu.stockpilot.domain.enums.Role.FARMER
              || role == bd.edu.diu.stockpilot.domain.enums.Role.TRADER) {
            for (int page = 0; ; page++) {
              var rows = sales.list(actor, "sales", null, null, null, page, 100);
              recorded.addAll(rows);
              if (rows.size() < 100) break;
            }
            for (int page = 0; ; page++) {
              var rows = billing.invoices(actor, null, page, 100);
              invoices.addAll(rows);
              if (rows.size() < 100) break;
            }
          }
          var view = new AccountsViewService().summarize(owned, recorded, invoices, from, to);
          BigDecimal quantity = BigDecimal.ZERO;
          for (var row : owned)
            quantity =
                quantity.add(
                    new BigDecimal(row.get("remaining_grams").toString()).movePointLeft(3));
          if (role == bd.edu.diu.stockpilot.domain.enums.Role.FARMER
              || role == bd.edu.diu.stockpilot.domain.enums.Role.TRADER) {
            var filter =
                new bd.edu.diu.stockpilot.application.inventory.InventoryFilter(
                    null, null, null, null, null, null, null, null, 0, 100);
            for (var row : intake.summaries(actor, filter, "total"))
              quantity = quantity.add(new BigDecimal(row.get("quantityKg").toString()));
          }
          view.put("storedQuantityKg", quantity.toPlainString());
          return view;
        });
  }

  public List<Map<String, Object>> marketComparisons(String actor, String product, String type) {
    accounts.requireActive(actor);
    Checks.id(product);
    if (!Set.of("WHOLESALE", "RETAIL").contains(type))
      throw new IllegalArgumentException("Unsupported price type");
    var today = clock.instant().atZone(java.time.ZoneId.of("Asia/Dhaka")).toLocalDate();
    List<Map<String, Object>> result = new ArrayList<>();
    for (var location : marketRepository.markets(null, 0, 100)) {
      if (location.get("active") != null
          && !"1".equals(location.get("active").toString())
          && !Boolean.TRUE.equals(location.get("active"))) continue;
      String market = location.get("id").toString(), source = "ACTUAL";
      var series =
          marketRepository.series(
              product,
              market,
              type,
              bd.edu.diu.stockpilot.domain.enums.DataProvenance.ACTUAL,
              today.minusDays(365),
              today);
      if (series.isEmpty()) {
        source = "SIMULATED";
        series =
            marketRepository.series(
                product,
                market,
                type,
                bd.edu.diu.stockpilot.domain.enums.DataProvenance.SIMULATED,
                today.minusDays(365),
                today);
      }
      if (series.isEmpty()) continue;
      var latest = series.get(series.size() - 1);
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("marketId", market);
      row.put("observedOn", latest.get("observed_on"));
      row.put("provenance", source);
      row.put(
          "priceBdtPerKg",
          new BigDecimal(latest.get("price_micro_bdt").toString())
              .movePointLeft(6)
              .toPlainString());
      result.add(row);
    }
    return result;
  }

  public Map<String, Object> marketPrices(String actor, String market, String type, String source) {
    accounts.requireActive(actor);
    Checks.id(market);
    marketRepository.market(market);
    if (!Set.of("WHOLESALE", "RETAIL").contains(type))
      throw new IllegalArgumentException("Unsupported price type");
    if (!Set.of("AUTO", "ACTUAL", "SIMULATED").contains(source))
      throw new IllegalArgumentException("Unsupported price source");
    var today = clock.instant().atZone(java.time.ZoneId.of("Asia/Dhaka")).toLocalDate();
    List<Map<String, Object>> items = new ArrayList<>();
    String latest = "";
    for (int page = 0; ; page++) {
      var products =
          catalog
              .products(
                  new bd.edu.diu.stockpilot.application.catalog.CatalogFilter(
                      null, null, null, null, true, page, 100, "name"))
              .getItems();
      for (var product : products) {
        String chosen = source.equals("AUTO") ? "ACTUAL" : source;
        var series =
            marketRepository.series(
                product.getDomain().getId(),
                market,
                type,
                bd.edu.diu.stockpilot.domain.enums.DataProvenance.valueOf(chosen),
                today.minusDays(365),
                today);
        if (source.equals("AUTO") && series.isEmpty()) {
          chosen = "SIMULATED";
          series =
              marketRepository.series(
                  product.getDomain().getId(),
                  market,
                  type,
                  bd.edu.diu.stockpilot.domain.enums.DataProvenance.SIMULATED,
                  today.minusDays(365),
                  today);
        }
        var provenance = bd.edu.diu.stockpilot.domain.enums.DataProvenance.valueOf(chosen);
        if (series.isEmpty()) continue;
        var observation = series.get(series.size() - 1);
        String date = observation.get("observed_on").toString();
        if (date.compareTo(latest) > 0) latest = date;
        List<bd.edu.diu.stockpilot.domain.market.MarketPriceRecord> records = new ArrayList<>();
        for (var row : series)
          records.add(
              new bd.edu.diu.stockpilot.domain.market.MarketPriceRecord(
                  product.getDomain().getId(),
                  market,
                  java.time.LocalDate.parse(row.get("observed_on").toString()),
                  new BigDecimal(row.get("price_micro_bdt").toString()).movePointLeft(6),
                  provenance));
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("productId", product.getDomain().getId());
        item.put("productName", product.getDomain().getName());
        item.put(
            "priceBdtPerKg",
            new BigDecimal(observation.get("price_micro_bdt").toString())
                .movePointLeft(6)
                .toPlainString());
        item.put("observedOn", date);
        item.put("provenance", chosen);
        item.putAll(bd.edu.diu.stockpilot.service.market.MarketPriceSelection.movement(series));
        item.put("source", observation.get("source"));
        for (String field : List.of("origin", "verification", "demo_environment"))
          item.put(field, observation.get(field));
        item.put(
            "trend",
            new bd.edu.diu.stockpilot.analysis.market.MarketAnalysis()
                .trends(records)
                .get("trend"));
        items.add(item);
      }
      if (products.size() < 100) break;
    }
    return Map.of(
        "items",
        items,
        "latestObservationDate",
        latest,
        "marketId",
        market,
        "priceType",
        type,
        "provenance",
        source);
  }
}
