package bd.edu.diu.stockpilot.domain.sales;

import bd.edu.diu.stockpilot.domain.enums.SaleOrigin;
import bd.edu.diu.stockpilot.domain.storage.StockRelease;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

public final class SalesTransaction {
    private final String id;
    private final StockRelease release;
    private final String intentId;
    private final SaleOrigin origin;
    private final BigDecimal quantityKg;
    private final BigDecimal revenue;
    private final BigDecimal transportCost;
    private final BigDecimal otherCost;
    private final BigDecimal initialCost;
    private final BigDecimal storageCost;
    private final Instant soldAt;

    public SalesTransaction(String id, StockRelease release, String intentId, SaleOrigin origin,
                            BigDecimal quantity, BigDecimal revenue, BigDecimal transport, BigDecimal other,
                            BigDecimal initialCost, BigDecimal storageCost, Instant at) {
        this.id = Checks.id(id);
        this.release = Objects.requireNonNull(release);
        this.origin = Objects.requireNonNull(origin);
        if ((origin == SaleOrigin.WAREHOUSE_DIRECT) != (intentId != null)) {
            throw new IllegalArgumentException("Direct sale requires intent; later sale must not have one");
        }
        this.intentId = intentId == null ? null : Checks.id(intentId);
        this.quantityKg = Checks.quantity(quantity);
        this.revenue = Checks.money(revenue);
        this.transportCost = Checks.money(transport);
        this.otherCost = Checks.money(other);
        this.initialCost = Checks.money(initialCost);
        this.storageCost = Checks.money(storageCost);
        this.soldAt = Checks.instant(at);
        if (this.quantityKg.compareTo(release.getUnsoldKg()) > 0 || soldAt.isBefore(release.getReleasedAt())
                || this.initialCost.compareTo(release.getInitialCost()) > 0
                || this.storageCost.compareTo(release.getStorageCost()) > 0) {
            throw new IllegalArgumentException("Sale record exceeds its release quantity/cost bounds or predates release");
        }
    }
    public String getId() { return id; }
    public StockRelease getRelease() { return release; }
    public String getIntentId() { return intentId; }
    public SaleOrigin getOrigin() { return origin; }
    public BigDecimal getQuantityKg() { return quantityKg; }
    public BigDecimal getRevenue() { return revenue; }
    public BigDecimal getTransportCost() { return transportCost; }
    public BigDecimal getOtherCost() { return otherCost; }
    public BigDecimal getInitialCost() { return initialCost; }
    public BigDecimal getStorageCost() { return storageCost; }
    public Instant getSoldAt() { return soldAt; }
}

