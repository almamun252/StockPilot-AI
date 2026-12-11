package bd.edu.diu.stockpilot.analysis.market;
import bd.edu.diu.stockpilot.domain.market.*;
import bd.edu.diu.stockpilot.domain.exception.InsufficientMarketDataException;
import java.math.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** Shared daily-series invariants; no interpolation or mixing of markets/provenance. */
public final class ForecastWindow {
    public static final MathContext PRECISION=MathContext.DECIMAL128;
    private final int days;
    private final BigDecimal maximumRatio;
    public ForecastWindow(int days,BigDecimal maximumRatio) {
        if (days<3 || days>365 || maximumRatio==null || maximumRatio.compareTo(BigDecimal.ONE)<=0 || maximumRatio.compareTo(BigDecimal.TEN)>0) { throw new IllegalArgumentException("Window must be3..365; plausibility ratio >1..10"); }
        this.days=days; this.maximumRatio=maximumRatio;
    }
    public List<MarketPriceRecord> select(List<MarketPriceRecord> observations,LocalDate target) {
        List<MarketPriceRecord> sorted=new ArrayList<>(observations); sorted.sort(Comparator.comparing(MarketPriceRecord::getBusinessDate));
        if (sorted.isEmpty()) { throw new InsufficientMarketDataException("No observations"); }
        MarketPriceRecord last=sorted.get(sorted.size()-1);
        long horizon=ChronoUnit.DAYS.between(last.getBusinessDate(),target);
        if (!Set.of(7L,14L,30L).contains(horizon)) { throw new IllegalArgumentException("Horizon must be7,14 or30 days after data cutoff"); }
        if (days<horizon || sorted.size()<days) { throw new InsufficientMarketDataException("Need at least window days and window>=horizon"); }
        Set<LocalDate> dates=new HashSet<>();
        for (MarketPriceRecord row:sorted) {
            if (!row.getProductId().equals(last.getProductId()) || !row.getMarket().equals(last.getMarket()) || row.getProvenance()!=last.getProvenance() || !dates.add(row.getBusinessDate())) {
                throw new IllegalArgumentException("Mixed series or duplicate dates");
            }
        }
        List<MarketPriceRecord> selected=List.copyOf(sorted.subList(sorted.size()-days,sorted.size()));
        for (int i=1;i<selected.size();i++) {
            if (!selected.get(i-1).getBusinessDate().plusDays(1).equals(selected.get(i).getBusinessDate())) { throw new InsufficientMarketDataException("Daily window contains missing/irregular dates; no imputation performed"); }
        }
        return selected;
    }
    public PriceForecast result(List<MarketPriceRecord> rows,LocalDate target,BigDecimal predicted,String name) {
        MarketPriceRecord last=rows.get(rows.size()-1); BigDecimal price=predicted.setScale(6,RoundingMode.HALF_UP);
        BigDecimal ratio=price.divide(last.getPricePerKg(),PRECISION);
        if (price.signum()<=0 || price.compareTo(new BigDecimal("1000000"))>0 || ratio.compareTo(maximumRatio)>0 || ratio.compareTo(BigDecimal.ONE.divide(maximumRatio,PRECISION))<0) {
            throw new InsufficientMarketDataException("Nonpositive or implausible forecast; configured ratio guard, not validated market limits");
        }
        return new PriceForecast(last.getProductId(),last.getMarket(),last.getBusinessDate(),target,price,last.getProvenance(),name);
    }
}
