package bd.edu.diu.stockpilot.analysis.market;
import bd.edu.diu.stockpilot.domain.port.PriceForecastingStrategy;
import bd.edu.diu.stockpilot.domain.market.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
public final class LinearRegression implements PriceForecastingStrategy {
    private final ForecastWindow window;
    public LinearRegression(ForecastWindow window) { this.window=java.util.Objects.requireNonNull(window); }
    @Override public PriceForecast forecast(List<MarketPriceRecord> observations,LocalDate target) {
        var rows=window.select(observations,target); LocalDate origin=rows.get(0).getBusinessDate();
        BigDecimal sx=BigDecimal.ZERO,sy=BigDecimal.ZERO,sxx=BigDecimal.ZERO,sxy=BigDecimal.ZERO;
        for (var row:rows) {
            BigDecimal x=BigDecimal.valueOf(ChronoUnit.DAYS.between(origin,row.getBusinessDate())),y=row.getPricePerKg();
            sx=sx.add(x); sy=sy.add(y); sxx=sxx.add(x.multiply(x)); sxy=sxy.add(x.multiply(y));
        }
        BigDecimal n=BigDecimal.valueOf(rows.size());
        BigDecimal slope=n.multiply(sxy).subtract(sx.multiply(sy)).divide(n.multiply(sxx).subtract(sx.multiply(sx)),ForecastWindow.PRECISION);
        BigDecimal intercept=sy.subtract(slope.multiply(sx)).divide(n,ForecastWindow.PRECISION);
        BigDecimal prediction=intercept.add(slope.multiply(BigDecimal.valueOf(ChronoUnit.DAYS.between(origin,target))));
        return window.result(rows,target,prediction,"LINEAR_REGRESSION");
    }
}
