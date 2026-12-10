package bd.edu.diu.stockpilot.domain.market;

import bd.edu.diu.stockpilot.domain.enums.DataProvenance;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

public final class MarketPriceRecord {
    private final String productId;
    private final String market;
    private final LocalDate businessDate;
    private final BigDecimal pricePerKg;
    private final DataProvenance provenance;
    public MarketPriceRecord(String productId, String market, LocalDate date, BigDecimal price, DataProvenance provenance) {
        this.productId = Checks.id(productId);
        this.market = Checks.text(market, "Market");
        this.businessDate = Objects.requireNonNull(date);
        this.pricePerKg = Checks.rate(price);
        this.provenance = Objects.requireNonNull(provenance);
        if (price.signum() <= 0) { throw new IllegalArgumentException("Observed price must be positive"); }
    }
    public String getProductId() { return productId; }
    public String getMarket() { return market; }
    public LocalDate getBusinessDate() { return businessDate; }
    public BigDecimal getPricePerKg() { return pricePerKg; }
    public DataProvenance getProvenance() { return provenance; }
}

