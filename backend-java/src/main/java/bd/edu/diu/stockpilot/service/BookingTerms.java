package bd.edu.diu.stockpilot.service;

import bd.edu.diu.stockpilot.domain.billing.StorageRate;
import bd.edu.diu.stockpilot.domain.enums.StorageType;
import bd.edu.diu.stockpilot.domain.owned.OwnedStock;
import bd.edu.diu.stockpilot.domain.storage.StorageUnit;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

/** Shared booking rules for the web server and offline Android adapter. */
public final class BookingTerms {
  public static final ZoneId DHAKA = ZoneId.of("Asia/Dhaka");
  private final BigDecimal quantity;
  private final LocalDate arrival;
  private final int days;
  private final StorageType type;

  public BookingTerms(BigDecimal quantity, LocalDate arrival, int days, StorageType type) {
    this.quantity = Checks.quantity(quantity);
    this.arrival = Objects.requireNonNull(arrival, "Arrival date is required");
    if (days < 1 || days > 3650)
      throw new IllegalArgumentException("Storage duration must be 1 to 3650 days");
    this.days = days;
    this.type = Objects.requireNonNull(type, "Storage type is required");
  }

  public void validateArrival(LocalDate today) {
    if (arrival.isBefore(today) || arrival.isAfter(today.plusYears(2))) {
      throw new IllegalArgumentException("Choose an arrival date within the next two years");
    }
  }

  public BigDecimal quantity() {
    return quantity;
  }

  public LocalDate arrival() {
    return arrival;
  }

  public int days() {
    return days;
  }

  public StorageType type() {
    return type;
  }

  public LocalDate collection() {
    return arrival.plusDays(days);
  }

  public Map<String, Object> quote(StorageUnit unit, StorageRate rate, BigDecimal available) {
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("unitId", unit.getId());
    result.put("storageType", unit.getStorageType().name());
    result.put("availableKg", available.toPlainString());
    result.put("rateId", rate.getId());
    result.put("rateBdt", unit.effectiveRate(rate).toPlainString());
    result.put("billingPeriod", rate.getPeriod().name());
    result.put(
        "estimatedStorageBdt",
        new BillingService()
            .calculateCharge(
                unit,
                rate,
                quantity,
                arrival.atStartOfDay(DHAKA).toInstant(),
                collection().atStartOfDay(DHAKA).toInstant())
            .toPlainString());
    result.put("estimatedTotalBdt", result.get("estimatedStorageBdt"));
    return result;
  }

  public Map<String, Object> details() {
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("quantityKg", quantity.toPlainString());
    result.put("arrivalOn", arrival.toString());
    result.put("durationDays", days);
    result.put("storageType", type.name());
    result.put("collectionOn", collection().toString());
    return result;
  }

  public static BookingTerms read(Map<String, Object> data) {
    try {
      return new BookingTerms(
          new BigDecimal(String.valueOf(data.get("quantityKg"))),
          LocalDate.parse(String.valueOf(data.get("arrivalOn"))),
          new BigDecimal(String.valueOf(data.get("durationDays"))).intValueExact(),
          StorageType.valueOf(String.valueOf(data.get("storageType"))));
    } catch (ArithmeticException | DateTimeException error) {
      throw new IllegalArgumentException("Check booking dates, quantity and duration", error);
    }
  }

  public static int extensionDays(Object value) {
    try {
      int days = new BigDecimal(String.valueOf(value)).intValueExact();
      if (days >= 1 && days <= 3650) return days;
    } catch (ArithmeticException | NumberFormatException error) {
      throw new IllegalArgumentException("Enter a whole number of additional days", error);
    }
    throw new IllegalArgumentException("Extension must be 1 to 3650 days");
  }

  public static BigDecimal availableStock(BigDecimal remaining, BigDecimal committed) {
    return remaining.subtract(committed);
  }

  public static BigDecimal transferCost(
      BigDecimal remaining, BigDecimal remainingCost, BigDecimal moved) {
    // Reuse the owned-stock allocation rule, including its final-lot rounding.
    return new OwnedStock(remaining, remainingCost).sell(moved);
  }
}
