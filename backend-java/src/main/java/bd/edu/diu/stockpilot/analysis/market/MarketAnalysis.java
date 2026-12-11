package bd.edu.diu.stockpilot.analysis.market;
import bd.edu.diu.stockpilot.domain.market.MarketPriceRecord;
import bd.edu.diu.stockpilot.domain.port.PriceForecastingStrategy;
import bd.edu.diu.stockpilot.domain.exception.InsufficientMarketDataException;
import java.math.*;
import java.time.*;
import java.util.*;

/** Descriptive price levels and chronological walk-forward metrics; no accuracy claim. */
public final class MarketAnalysis {
    private static final MathContext MC=MathContext.DECIMAL128;
    private String text(BigDecimal value) { return value.setScale(6,RoundingMode.HALF_UP).toPlainString(); }
    public Map<String,Object> trends(List<MarketPriceRecord> input) {
        if (input.isEmpty()) { return Map.of("status","INSUFFICIENT_DATA","reason","No observations"); }
        var rows=new ArrayList<>(input); rows.sort(Comparator.comparing(MarketPriceRecord::getBusinessDate));
        BigDecimal sum=BigDecimal.ZERO,min=rows.get(0).getPricePerKg(),max=min;
        for (var row:rows) { BigDecimal price=row.getPricePerKg(); sum=sum.add(price); min=min.min(price); max=max.max(price); }
        BigDecimal average=sum.divide(BigDecimal.valueOf(rows.size()),MC),squared=BigDecimal.ZERO;
        for (var row:rows) { BigDecimal deviation=row.getPricePerKg().subtract(average); squared=squared.add(deviation.multiply(deviation)); }
        BigDecimal sigma=squared.divide(BigDecimal.valueOf(rows.size()),MC).sqrt(MC);
        BigDecimal first=rows.get(0).getPricePerKg(),last=rows.get(rows.size()-1).getPricePerKg(),change=last.subtract(first);
        Map<String,Object> out=new LinkedHashMap<>(); out.put("status",rows.size()<2 ? "INSUFFICIENT_DATA" : "CALCULATED");
        out.put("observations",rows.size()); out.put("latestObservedPriceBdtPerKg",text(last)); out.put("averageBdtPerKg",text(average));
        out.put("minimumBdtPerKg",text(min)); out.put("maximumBdtPerKg",text(max)); out.put("changeBdtPerKg",text(change));
        out.put("percentageChange",first.signum()==0 ? null : text(change.multiply(BigDecimal.valueOf(100)).divide(first,MC)));
        out.put("populationPriceStdDevBdtPerKg",text(sigma));
        out.put("trend",rows.size()<2 ? "INSUFFICIENT_DATA" : change.signum()>0 ? "INCREASING" : change.signum()<0 ? "DECREASING" : "STABLE");
        out.put("method","First-to-last direction; population standard deviation of observed price levels; no interpolation or time weighting"); return out;
    }
    public Map<String,Object> evaluate(List<MarketPriceRecord> observations,PriceForecastingStrategy strategy,int horizon) {
        if (!Set.of(7,14,30).contains(horizon)) { throw new IllegalArgumentException("Unsupported horizon"); }
        var rows=new ArrayList<>(observations); rows.sort(Comparator.comparing(MarketPriceRecord::getBusinessDate));
        BigDecimal absolute=BigDecimal.ZERO,squared=BigDecimal.ZERO,percentage=BigDecimal.ZERO; int pairs=0,mapePairs=0,skipped=0;
        List<Map<String,Object>> details=new ArrayList<>();
        for (var actual:rows) {
            LocalDate cutoff=actual.getBusinessDate().minusDays(horizon); List<MarketPriceRecord> training=new ArrayList<>();
            for (var candidate:rows) { if (!candidate.getBusinessDate().isAfter(cutoff)) { training.add(candidate); } }
            if (training.isEmpty() || !training.get(training.size()-1).getBusinessDate().equals(cutoff)) { skipped++; continue; }
            try {
                // Dependency: the strategy sees only observations available at the historical cutoff.
                var forecast=strategy.forecast(training,actual.getBusinessDate()); BigDecimal error=forecast.getPredictedPrice().subtract(actual.getPricePerKg());
                absolute=absolute.add(error.abs()); squared=squared.add(error.multiply(error)); pairs++;
                if (actual.getPricePerKg().signum()!=0) { percentage=percentage.add(error.abs().divide(actual.getPricePerKg().abs(),MC)); mapePairs++; }
                details.add(Map.of("target",actual.getBusinessDate(),"cutoff",cutoff,"actual",actual.getPricePerKg().toPlainString(),"predicted",forecast.getPredictedPrice().toPlainString()));
            } catch (InsufficientMarketDataException | ArithmeticException ex) { skipped++; }
        }
        Map<String,Object> result=new LinkedHashMap<>(); result.put("status",pairs<2 ? "INSUFFICIENT_DATA" : "CALCULATED_NOT_INDEPENDENTLY_VERIFIED"); result.put("pairs",pairs); result.put("skippedTargets",skipped);
        result.put("maeBdtPerKg",pairs==0 ? null : text(absolute.divide(BigDecimal.valueOf(pairs),MC)));
        result.put("rmseBdtPerKg",pairs==0 ? null : text(squared.divide(BigDecimal.valueOf(pairs),MC).sqrt(MC)));
        result.put("mapePercent",mapePairs==0 ? null : text(percentage.multiply(BigDecimal.valueOf(100)).divide(BigDecimal.valueOf(mapePairs),MC)));
        result.put("mapePairs",mapePairs); result.put("method","Walk-forward; cutoff=target-horizon; zero actuals excluded only from MAPE"); result.put("details",details); return result;
    }
}
