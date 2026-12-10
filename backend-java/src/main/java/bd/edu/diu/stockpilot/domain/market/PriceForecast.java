package bd.edu.diu.stockpilot.domain.market;

import bd.edu.diu.stockpilot.domain.enums.DataProvenance;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

public final class PriceForecast {
    private final String productId;
    private final String market;
    private final LocalDate asOfDate;
    private final LocalDate targetDate;
    private final BigDecimal predictedPrice;
    private final DataProvenance inputProvenance;
    private final String method;

    public PriceForecast(String productId, String market, LocalDate asOf, LocalDate target,
                         BigDecimal price, DataProvenance provenance, String method) {
        this.productId = Checks.id(productId);
        this.market = Checks.text(market, "Market");
        this.asOfDate = Objects.requireNonNull(asOf);
        this.targetDate = Objects.requireNonNull(target);
        this.predictedPrice = Checks.rate(price);
        this.inputProvenance = Objects.requireNonNull(provenance);
        this.method = Checks.text(method, "Forecast method");
        if (!target.isAfter(asOf) || price.signum() <= 0) { throw new IllegalArgumentException("Forecast needs positive price and future target date"); }
    }
    public String getProductId() { return productId; }
    public String getMarket() { return market; }
    public LocalDate getAsOfDate() { return asOfDate; }
    public LocalDate getTargetDate() { return targetDate; }
    public BigDecimal getPredictedPrice() { return predictedPrice; }
    public DataProvenance getInputProvenance() { return inputProvenance; }
    public String getMethod() { return method; }
}

