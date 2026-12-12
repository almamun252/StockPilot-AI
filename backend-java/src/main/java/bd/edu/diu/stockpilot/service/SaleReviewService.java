package bd.edu.diu.stockpilot.service;

import bd.edu.diu.stockpilot.domain.market.ProfitAnalysis;
import bd.edu.diu.stockpilot.domain.owned.OwnedStock;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.*;
import java.util.*;

/** A read-only calculation reused by REST and Android; it never changes the persisted stock. */
public final class SaleReviewService {
  public Map<String, Object> cost(BigDecimal quantity, BigDecimal price) {
    quantity = Checks.quantity(quantity);
    price = Checks.rate(price);
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("totalBdt", Checks.roundedMoney(quantity.multiply(price)).toPlainString());
    result.put(
        "halfKg", quantity.divide(new BigDecimal("2"), 3, RoundingMode.DOWN).toPlainString());
    result.put("fullKg", quantity.toPlainString());
    return result;
  }

  public Map<String, Object> review(
      BigDecimal available,
      BigDecimal costPool,
      BigDecimal storagePool,
      boolean complete,
      BigDecimal quantity,
      BigDecimal price,
      BigDecimal transport,
      BigDecimal handling,
      BigDecimal other,
      boolean alreadyReleased) {
    quantity = Checks.quantity(quantity);
    price = Checks.rate(price);
    // Encapsulation and cost-allocation behavior come from the actual stock domain class.
    OwnedStock stock = new OwnedStock(available, costPool);
    BigDecimal allocated = stock.allocatedCost(quantity);
    BigDecimal storage = new OwnedStock(available, storagePool).allocatedCost(quantity);
    BigDecimal revenue = Checks.roundedMoney(quantity.multiply(price));
    BigDecimal expenses = BigDecimal.ZERO;
    boolean expensesKnown = true;
    for (BigDecimal expense : Arrays.asList(transport, handling, other)) {
      if (expense == null) {
        complete = false;
        expensesKnown = false;
      } else expenses = expenses.add(Checks.money(expense));
    }
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("quantityKg", quantity.toPlainString());
    result.put("revenueBdt", revenue.toPlainString());
    result.put("allocatedCostBdt", allocated.toPlainString());
    result.put("storageCostBdt", storage.toPlainString());
    result.put("sellingExpensesBdt", expensesKnown ? expenses.toPlainString() : null);
    result.put(
        "profitBdt",
        complete
            ? new ProfitAnalysis(
                    revenue,
                    allocated,
                    storage,
                    transport,
                    handling.add(other),
                    "Read-only agreed-sale review")
                .getNetProfit()
                .toPlainString()
            : null);
    result.put(
        "otherWithHandlingBdt",
        handling == null || other == null ? null : handling.add(other).toPlainString());
    result.put("remainingKg", available.subtract(quantity).toPlainString());
    result.put("inventoryAlreadyReleased", alreadyReleased);
    result.put("costsComplete", complete);
    result.put("isEstimate", true);
    return result;
  }
}
