package bd.edu.diu.stockpilot.analysis.market;
import bd.edu.diu.stockpilot.domain.port.PriceForecastingStrategy;
import bd.edu.diu.stockpilot.domain.market.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
public final class WeightedMovingAverage implements PriceForecastingStrategy {
    private final ForecastWindow window;
    public WeightedMovingAverage(ForecastWindow window) { this.window=java.util.Objects.requireNonNull(window); }
    @Override public PriceForecast forecast(List<MarketPriceRecord> observations,LocalDate target) {
        var rows=window.select(observations,target); BigDecimal total=BigDecimal.ZERO,weights=BigDecimal.ZERO;
        for (int i=0;i<rows.size();i++) { BigDecimal weight=BigDecimal.valueOf(i+1); total=total.add(rows.get(i).getPricePerKg().multiply(weight)); weights=weights.add(weight); }
        return window.result(rows,target,total.divide(weights,ForecastWindow.PRECISION),"WEIGHTED_MOVING_AVERAGE");
    }
}
