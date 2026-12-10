package bd.edu.diu.stockpilot.domain.port;

import bd.edu.diu.stockpilot.domain.market.*;
import java.time.LocalDate;
import java.util.List;

public interface PriceForecastingStrategy {
    PriceForecast forecast(List<MarketPriceRecord> observations, LocalDate targetDate);
}

