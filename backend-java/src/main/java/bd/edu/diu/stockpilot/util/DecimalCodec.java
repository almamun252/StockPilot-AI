package bd.edu.diu.stockpilot.util;

import java.math.BigDecimal;

/** Exact persistence-ready conversions; this class does not access a database. */
public final class DecimalCodec {
    private DecimalCodec() { }
    public static long toGrams(BigDecimal kilograms) {
        // Persisted remaining balances may be zero after full withdrawal; operation inputs stay positive.
        if (kilograms != null && kilograms.signum() == 0) { return 0L; }
        return Checks.quantity(kilograms).movePointRight(3).longValueExact();
    }
    public static long toPaisa(BigDecimal bdt) {
        return Checks.money(bdt).movePointRight(2).longValueExact();
    }
    public static long toRateMicros(BigDecimal rate) {
        return Checks.rate(rate).movePointRight(6).longValueExact();
    }
}

