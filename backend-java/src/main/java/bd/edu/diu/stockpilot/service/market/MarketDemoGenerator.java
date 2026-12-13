package bd.edu.diu.stockpilot.service.market;

import java.nio.charset.StandardCharsets;
import java.util.*;

/** Reproducible invented prices; these formulas are not calibrated market predictions. */
public final class MarketDemoGenerator {
  public static String id(String value) {
    return UUID.nameUUIDFromBytes(("stockpilot-v5|" + value).getBytes(StandardCharsets.UTF_8))
        .toString();
  }

  public static long priceMicro(long basePaisa, int product, int market, int day, boolean retail) {
    long trend = (product % 3 - 1) * (day - 90) * 3;
    int phase = (day + product * 7) % 90;
    long season = (phase < 45 ? phase : 90 - phase) * 12 - 270;
    long daily = ((day * 17 + product * 13 + market * 7) % 11 - 5) * 9;
    long factor = 10000 + (market % 7 - 3) * 120 + trend + season + daily;
    java.math.BigDecimal price =
        java.math.BigDecimal.valueOf(basePaisa, 2)
            .multiply(java.math.BigDecimal.valueOf(factor, 4));
    if (retail)
      price = price.multiply(java.math.BigDecimal.valueOf(10800 + (product % 4) * 200, 4));
    return price.setScale(6, java.math.RoundingMode.HALF_UP).movePointRight(6).longValueExact();
  }
}
