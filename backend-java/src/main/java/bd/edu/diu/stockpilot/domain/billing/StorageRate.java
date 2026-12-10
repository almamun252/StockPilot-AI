package bd.edu.diu.stockpilot.domain.billing;

import bd.edu.diu.stockpilot.domain.enums.BillingPeriod;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

// Final immutable snapshot: a new rate cannot retroactively change a stored batch.
public final class StorageRate {
    private final String id;
    private final String unitId;
    private final Instant effectiveFrom;
    private final BillingPeriod period;
    private final BigDecimal baseRate;
    private final BigDecimal energyRate;
    private final BigDecimal ventilationRate;
    private final String currency;

    public StorageRate(String id, String unitId, Instant from, BillingPeriod period,
                       BigDecimal base, BigDecimal energy, BigDecimal ventilation) {
        // Constructor overloading: the initial application has a useful BDT default.
        this(id, unitId, from, period, base, energy, ventilation, "BDT");
    }
    public StorageRate(String id, String unitId, Instant from, BillingPeriod period,
                       BigDecimal base, BigDecimal energy, BigDecimal ventilation, String currency) {
        this.id = Checks.id(id);
        this.unitId = Checks.id(unitId);
        this.effectiveFrom = Checks.instant(from);
        this.period = Objects.requireNonNull(period);
        this.baseRate = Checks.rate(base);
        this.energyRate = Checks.rate(energy);
        this.ventilationRate = Checks.rate(ventilation);
        if (!"BDT".equals(currency)) { throw new IllegalArgumentException("Only BDT is supported"); }
        this.currency = currency;
    }
    public String getId() { return id; }
    public String getUnitId() { return unitId; }
    public Instant getEffectiveFrom() { return effectiveFrom; }
    public BillingPeriod getPeriod() { return period; }
    public BigDecimal getBaseRate() { return baseRate; }
    public BigDecimal getEnergyRate() { return energyRate; }
    public BigDecimal getVentilationRate() { return ventilationRate; }
    public String getCurrency() { return currency; }
}

