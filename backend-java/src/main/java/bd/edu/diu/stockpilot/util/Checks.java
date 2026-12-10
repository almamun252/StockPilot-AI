package bd.edu.diu.stockpilot.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Shared input checks; business state transitions stay in domain objects. */
public final class Checks {
    public static final BigDecimal MAX_QUANTITY_KG = new BigDecimal("1000000000.000");
    public static final BigDecimal MAX_MONEY_BDT = new BigDecimal("1000000000000.00");
    private Checks() { }

    public static String id(String value) {
        String text = text(value, "ID");
        UUID parsed = UUID.fromString(text);
        if (!parsed.toString().equalsIgnoreCase(text)) {
            throw new IllegalArgumentException("ID must be a canonical UUID");
        }
        return parsed.toString();
    }

    public static String text(String value, String field) {
        Objects.requireNonNull(value, field + " is required");
        String result = value.strip();
        if (result.isEmpty() || result.length() > 254) {
            throw new IllegalArgumentException(field + " must contain 1 to 254 characters");
        }
        return result;
    }

    public static BigDecimal quantity(BigDecimal value) {
        BigDecimal result = decimal(value, 3, MAX_QUANTITY_KG, "Quantity");
        if (result.signum() <= 0) {
            throw new IllegalArgumentException("Quantity must be positive");
        }
        return result;
    }

    public static BigDecimal money(BigDecimal value) {
        return decimal(value, 2, MAX_MONEY_BDT, "Money");
    }

    public static BigDecimal roundedMoney(BigDecimal value) {
        Objects.requireNonNull(value, "Money is required");
        return money(value.setScale(2, RoundingMode.HALF_UP));
    }

    public static BigDecimal rate(BigDecimal value) {
        return decimal(value, 6, new BigDecimal("1000000.000000"), "Rate");
    }

    private static BigDecimal decimal(BigDecimal value, int scale, BigDecimal max, String field) {
        Objects.requireNonNull(value, field + " is required");
        BigDecimal result = value.setScale(scale, RoundingMode.UNNECESSARY);
        if (result.signum() < 0 || result.compareTo(max) > 0) {
            throw new IllegalArgumentException(field + " is outside the supported range");
        }
        return result;
    }

    public static Instant instant(Instant value) {
        Objects.requireNonNull(value, "Timestamp is required");
        if (value.getNano() != 0) {
            throw new IllegalArgumentException("Timestamps must use whole seconds");
        }
        return value;
    }
}

