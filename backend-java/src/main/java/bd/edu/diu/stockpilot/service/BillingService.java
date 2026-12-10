package bd.edu.diu.stockpilot.service;

import bd.edu.diu.stockpilot.domain.billing.StorageRate;
import bd.edu.diu.stockpilot.domain.storage.*;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.*;
import java.time.*;
import java.util.Objects;

public final class BillingService {
    public BigDecimal calculateCharge(StorageUnit unit, StorageRate rate, BigDecimal quantityKg,
                                      Instant start, Instant end) {
        Objects.requireNonNull(unit);
        Checks.instant(start);
        Checks.instant(end);
        BigDecimal quantity = Checks.quantity(quantityKg);
        if (end.isBefore(start)) { throw new IllegalArgumentException("Billing interval cannot be negative"); }
        long seconds = Duration.between(start, end).getSeconds();
        BigDecimal charge = quantity.multiply(unit.effectiveRate(rate))
                .multiply(BigDecimal.valueOf(seconds))
                .divide(BigDecimal.valueOf(rate.getPeriod().getSeconds()), MathContext.DECIMAL128);
        return Checks.roundedMoney(charge);
    }
    public BigDecimal estimate(StorageBatch batch, Instant asOf) {
        // Compile-time polymorphism: no extra handling fee is the explicit default.
        return estimate(batch, asOf, BigDecimal.ZERO);
    }
    public BigDecimal estimate(StorageBatch batch, Instant asOf, BigDecimal handlingCost) {
        Checks.instant(asOf);
        BigDecimal handling = Checks.money(handlingCost);
        if (asOf.isBefore(batch.getBilledUntil())) { throw new IllegalArgumentException("Estimate predates billing cursor"); }
        if (batch.getRemainingKg().signum() == 0) { return handling; }
        return Checks.money(calculateCharge(batch.getUnit(), batch.getRate(), batch.getRemainingKg(),
                batch.getBilledUntil(), asOf).add(handling));
    }
}

