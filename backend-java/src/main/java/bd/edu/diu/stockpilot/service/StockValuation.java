package bd.edu.diu.stockpilot.service;

import bd.edu.diu.stockpilot.util.Checks;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

public final class StockValuation {
  private StockValuation() {}

  public static Map<String, Object> estimate(
      BigDecimal quantity, BigDecimal price, BigDecimal investment) {
    Map<String, Object> result = new LinkedHashMap<>();
    BigDecimal value = price == null ? null : Checks.roundedMoney(quantity.multiply(price));
    result.put("estimatedValueBdt", value == null ? null : value.toPlainString());
    result.put(
        "estimatedProfitBdt",
        value == null || investment == null
            ? null
            : Checks.roundedMoney(value.subtract(investment)).toPlainString());
    return result;
  }
}
