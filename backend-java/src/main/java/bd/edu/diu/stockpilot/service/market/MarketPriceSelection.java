package bd.edu.diu.stockpilot.service.market;

import java.math.*;
import java.util.*;

/** Selects one provenance at a time and calculates comparable price movement in Java. */
public final class MarketPriceSelection {
  public static String choose(List<?> actual) {
    return actual.isEmpty() ? "SIMULATED" : "ACTUAL";
  }

  public static Map<String, Object> movement(List<Map<String, Object>> series) {
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("direction", "UNAVAILABLE");
    result.put("changeBdt", null);
    result.put("changePercent", null);
    if (series.size() < 2) return result;
    var current = series.get(series.size() - 1);
    var previous = series.get(series.size() - 2);
    BigDecimal price = new BigDecimal(current.get("price_micro_bdt").toString()).movePointLeft(6),
        old = new BigDecimal(previous.get("price_micro_bdt").toString()).movePointLeft(6),
        delta = price.subtract(old);
    result.put(
        "direction",
        delta.signum() > 0 ? "INCREASING" : delta.signum() < 0 ? "DECREASING" : "STABLE");
    result.put("changeBdt", delta.toPlainString());
    result.put(
        "changePercent",
        delta.multiply(new BigDecimal("100")).divide(old, 6, RoundingMode.HALF_UP).toPlainString());
    result.put("previousObservedOn", previous.get("observed_on"));
    return result;
  }
}
