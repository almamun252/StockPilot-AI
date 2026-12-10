package bd.edu.diu.stockpilot.demo.provider;

import bd.edu.diu.stockpilot.domain.enums.DataProvenance;
import bd.edu.diu.stockpilot.domain.exception.InsufficientMarketDataException;
import bd.edu.diu.stockpilot.domain.market.*;
import bd.edu.diu.stockpilot.domain.port.PriceForecastingStrategy;
import bd.edu.diu.stockpilot.util.Checks;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** A configured classroom scenario, NOT a forecasting algorithm or prediction. */
public final class SyntheticScenarioStrategy implements PriceForecastingStrategy {
    private final BigDecimal configuredPrice;
    public SyntheticScenarioStrategy(BigDecimal configuredPrice) {
        this.configuredPrice = Checks.rate(configuredPrice);
        if (configuredPrice.signum() <= 0) { throw new IllegalArgumentException("Scenario price must be positive"); }
    }
    @Override
    public PriceForecast forecast(List<MarketPriceRecord> observations, LocalDate targetDate) {
        if (observations == null || observations.isEmpty()) { throw new InsufficientMarketDataException("No synthetic fixture observations supplied"); }
        MarketPriceRecord first = observations.get(0);
        LocalDate latest = first.getBusinessDate();
        for (MarketPriceRecord record : observations) {
            if (record.getProvenance() != DataProvenance.SIMULATED
                    || !record.getProductId().equals(first.getProductId()) || !record.getMarket().equals(first.getMarket())) {
                throw new IllegalArgumentException("Classroom strategy accepts one matching SIMULATED series only");
            }
            if (record.getBusinessDate().isAfter(latest)) { latest = record.getBusinessDate(); }
        }
        return new PriceForecast(first.getProductId(), first.getMarket(), latest, targetDate,
                configuredPrice, DataProvenance.SIMULATED, "CONFIGURED_SYNTHETIC_SCENARIO_NOT_A_PREDICTION");
    }
}

