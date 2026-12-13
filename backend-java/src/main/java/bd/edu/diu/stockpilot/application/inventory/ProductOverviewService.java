package bd.edu.diu.stockpilot.application.inventory;

import bd.edu.diu.stockpilot.application.operations.BatchDomainLoader;
import bd.edu.diu.stockpilot.application.owned.OwnedInventoryService;
import bd.edu.diu.stockpilot.domain.enums.DataProvenance;
import bd.edu.diu.stockpilot.infrastructure.demo.DemoEnvironment;
import bd.edu.diu.stockpilot.repository.*;
import bd.edu.diu.stockpilot.service.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.transaction.support.TransactionTemplate;

public final class ProductOverviewService {
  private final OwnedInventoryService owned;
  private final IntakeService intake;
  private final BookingLedger bookings;
  private final StorageOperationsRepository storage;
  private final BatchDomainLoader batches;
  private final MarketRepository market;
  private final DemoEnvironment demo;
  private final TransactionTemplate transactions;
  private final Clock clock;

  public ProductOverviewService(
      OwnedInventoryService owned,
      IntakeService intake,
      BookingLedger bookings,
      StorageOperationsRepository storage,
      BatchDomainLoader batches,
      MarketRepository market,
      DemoEnvironment demo,
      TransactionTemplate transactions,
      Clock clock) {
    this.owned = owned;
    this.intake = intake;
    this.bookings = bookings;
    this.storage = storage;
    this.batches = batches;
    this.market = market;
    this.demo = demo;
    this.transactions = transactions;
    this.clock = clock;
  }

  public Map<String, Object> summary(String actor) {
    return transactions.execute(
        tx -> {
          var workspace = owned.workspace(actor);
          String role = String.valueOf(workspace.get("role"));
          BigDecimal quantity =
              new BigDecimal(owned.productSummary(actor).get("remainingQuantityKg").toString());
          if (Set.of("FARMER", "TRADER").contains(role)) {
            var totals =
                intake.summaries(
                    actor,
                    new InventoryFilter(actor, null, null, null, "ACTIVE", "", null, null, 0, 20),
                    "total");
            if (!totals.isEmpty())
              quantity = quantity.add(new BigDecimal(totals.get(0).get("quantityKg").toString()));
          }
          return Map.of("quantityKg", quantity.toPlainString());
        });
  }

  public Map<String, Object> overview(String actor, String context, String id, String marketId) {
    return transactions.execute(
        tx -> {
          Map<String, Object> out = new LinkedHashMap<>();
          BigDecimal remaining, investment = null;
          String product;
          if ("OWNED".equals(context)) {
            var details = owned.detail(actor, id);
            product = details.get("product_id").toString();
            remaining = new BigDecimal(details.get("quantityKg").toString());
            if (details.get("acquisition_paisa") instanceof Number recorded)
              out.put(
                  "acquisitionBdt", BigDecimal.valueOf(recorded.longValue(), 2).toPlainString());
            if (((Number) details.get("costs_complete")).intValue() == 1)
              investment = new BigDecimal(details.get("remainingInvestmentBdt").toString());
            out.put("realizedSalesBdt", details.get("salesRevenueBdt"));
            out.put("realizedProfitBdt", details.get("realizedProfitBdt"));
            var paid = BigDecimal.ZERO;
            for (Object entry : (List<?>) details.get("expenses")) {
              var expense = (Map<?, ?>) entry;
              if (expense.get("paid") instanceof Number value
                  && value.intValue() == 1
                  && expense.get("amountBdt") != null)
                paid = paid.add(new BigDecimal(expense.get("amountBdt").toString()));
            }
            out.put("recordedOperatingCostBdt", paid.toPlainString());
          } else if ("BATCH".equals(context)) {
            var row = intake.batch(actor, id);
            var request = intake.request(actor, row.getRequestId());
            var booking = bookings.plan(row.getRequestId());
            product = request.getProductId();
            remaining = row.getRemainingKg();
            var batch = batches.batch(id).getBatch();
            BigDecimal accrued = new BillingService().estimate(batch, clock.instant());
            BigDecimal closed = BigDecimal.ZERO;
            for (var charge : storage.charges(id))
              closed =
                  closed.add(
                      BigDecimal.valueOf(((Number) charge.get("amount_paisa")).longValue(), 2));
            out.put("storageCostBdt", closed.add(accrued).toPlainString());
            if (!Boolean.FALSE.equals(booking.get("costsComplete"))) {
              out.put("acquisitionBdt", row.getInitialCostBdt().toPlainString());
              investment =
                  batch.getRemainingInitialCost().add(batch.getRemainingStorageCost()).add(accrued);
            }
          } else throw new IllegalArgumentException("Unknown product context");
          BigDecimal price = null;
          if (marketId != null && !marketId.isBlank()) {
            LocalDate date = LocalDate.now(clock.withZone(BookingTerms.DHAKA));
            for (DataProvenance source : List.of(DataProvenance.ACTUAL, DataProvenance.SIMULATED)) {
              if (source == DataProvenance.SIMULATED && !demo.enabled()) break;
              var series =
                  market.series(product, marketId, "WHOLESALE", source, date.minusDays(90), date);
              if (!series.isEmpty()) {
                var latest = series.get(series.size() - 1);
                price = BigDecimal.valueOf(((Number) latest.get("price_micro_bdt")).longValue(), 6);
                out.put("priceBdtPerKg", price.toPlainString());
                out.put("priceObservedOn", latest.get("observed_on"));
                out.put("priceSource", source.name());
                break;
              }
            }
          }
          out.putAll(StockValuation.estimate(remaining, price, investment));
          return out;
        });
  }
}
