package bd.edu.diu.stockpilot.service.market;

import bd.edu.diu.stockpilot.util.Checks;
import java.math.*;
import java.util.*;

/** Deterministic warnings explain unusual values without changing the reporter's price. */
public final class MarketPriceValidationService {
  private final BigDecimal threshold;

  public MarketPriceValidationService(BigDecimal threshold) {
    if (threshold == null || threshold.signum() <= 0 || threshold.compareTo(BigDecimal.TEN) > 0)
      throw new IllegalArgumentException("Invalid anomaly threshold");
    this.threshold = threshold;
  }

  public BigDecimal getThreshold() {
    return threshold;
  }

  public long microPrice(String text) {
    BigDecimal value;
    try {
      value = Checks.rate(new BigDecimal(text));
    } catch (ArithmeticException error) {
      throw new IllegalArgumentException("Price supports at most six decimal places");
    }
    if (value.signum() <= 0 || value.compareTo(new BigDecimal("1000000")) > 0)
      throw new IllegalArgumentException(
          "Price must be greater than zero and at most 1000000 BDT/kg");
    return value.movePointRight(6).longValueExact();
  }

  public List<String> warnings(BigDecimal price, BigDecimal previous, BigDecimal wholesale) {
    List<String> warnings = new ArrayList<>();
    if (previous != null
        && previous.signum() > 0
        && price.subtract(previous).abs().compareTo(previous.multiply(threshold)) > 0)
      warnings.add(
          "This price is unusually different from the previous observation. Please check it"
              + " again.");
    if (wholesale != null && price.compareTo(wholesale) < 0)
      warnings.add("Retail is below wholesale. Please check and explain this observation.");
    return warnings;
  }
}
