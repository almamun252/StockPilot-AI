package bd.edu.diu.stockpilot.demo;

import bd.edu.diu.stockpilot.demo.provider.SyntheticScenarioStrategy;
import bd.edu.diu.stockpilot.domain.market.*;
import bd.edu.diu.stockpilot.domain.port.*;
import bd.edu.diu.stockpilot.local.*;
import bd.edu.diu.stockpilot.service.ProfitAnalysisService;
import java.io.IOException;
import java.math.MathContext;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

public final class ForecastConsoleDemo {
    private ForecastConsoleDemo() { }
    public static double displayRelativeErrorPercent(PriceForecast scenario, MarketPriceRecord reference) {
        double relative = scenario.getPredictedPrice().subtract(reference.getPricePerKg())
                .divide(reference.getPricePerKg(), MathContext.DECIMAL64).doubleValue();
        // Math operates on a nonmonetary approximate display metric, never on BDT balances.
        return Math.round(Math.abs(relative) * 10000.0) / 100.0;
    }
    public static void main(String[] args) throws IOException {
        System.out.println("SYNTHETIC scenario and local file data; NOT live prices, AI or a production forecast");
        DemoData data = new DemoData();
        MarketDataProvider market = new CsvMarketDataProvider(Path.of("src/main/resources/demo-market-prices.csv"));
        List<MarketPriceRecord> prices = market.fetchPrices(data.product, " SYNTHETIC DHAKA ", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 3));
        PriceForecastingStrategy strategy = new SyntheticScenarioStrategy(DemoData.number("35.00"));
        PriceForecast scenario = strategy.forecast(prices, LocalDate.of(2026, 12, 6));
        ProfitAnalysis result = new ProfitAnalysisService(data.billing).analyze(data.batch, scenario, DemoData.number("100.00"));
        AIProvider provider = new UnavailableAIProvider();
        AIRecommendation recommendation = provider.recommend(new RecommendationContext(data.batch));
        System.out.println("Loaded " + prices.size() + " " + prices.get(0).getProvenance() + " file rows");
        System.out.println("Scenario BDT=" + scenario.getPredictedPrice() + ", approximate relative difference %=" + displayRelativeErrorPercent(scenario, prices.get(0)));
        System.out.println("Scenario net BDT=" + result.getNetProfit() + "; " + result.getAssumptions());
        System.out.println("AI outcome=" + recommendation.getAction() + ", status=" + recommendation.getStatus());
    }
}

