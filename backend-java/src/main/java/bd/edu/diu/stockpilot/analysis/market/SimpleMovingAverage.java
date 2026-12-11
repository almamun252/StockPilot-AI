package bd.edu.diu.stockpilot.analysis.market;
import bd.edu.diu.stockpilot.domain.port.PriceForecastingStrategy;
import bd.edu.diu.stockpilot.domain.market.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
public final class SimpleMovingAverage implements PriceForecastingStrategy {
    private final ForecastWindow window;
    public SimpleMovingAverage(ForecastWindow window) { this.window=java.util.Objects.requireNonNull(window); }
    // Runtime polymorphism: callers depend on the existing strategy interface.
    @Override public PriceForecast forecast(List<MarketPriceRecord> observations,LocalDate target) {
        var rows=window.select(observations,target); BigDecimal total=BigDecimal.ZERO;
        for (var row:rows) { total=total.add(row.getPricePerKg()); }
        return window.result(rows,target,total.divide(BigDecimal.valueOf(rows.size()),ForecastWindow.PRECISION),"SIMPLE_MOVING_AVERAGE");
    }
}
