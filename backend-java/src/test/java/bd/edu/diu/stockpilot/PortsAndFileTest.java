package bd.edu.diu.stockpilot;

import bd.edu.diu.stockpilot.demo.DemoData;
import bd.edu.diu.stockpilot.demo.StorageConsoleDemo;
import bd.edu.diu.stockpilot.demo.provider.SyntheticScenarioStrategy;
import bd.edu.diu.stockpilot.domain.enums.*;
import bd.edu.diu.stockpilot.domain.exception.InsufficientMarketDataException;
import bd.edu.diu.stockpilot.domain.market.*;
import bd.edu.diu.stockpilot.domain.port.*;
import bd.edu.diu.stockpilot.local.*;
import bd.edu.diu.stockpilot.util.CsvPriceReader;
import org.junit.jupiter.api.Test;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;
import static bd.edu.diu.stockpilot.demo.DemoData.*;
import static org.junit.jupiter.api.Assertions.*;

class PortsAndFileTest {
    private Path file(String name, String contents) throws IOException {
        Path directory=Path.of("target/test-data");
        Files.createDirectories(directory);
        Path file=directory.resolve(name);
        Files.writeString(file,contents,StandardCharsets.UTF_8);
        return file;
    }
    @Test void marketInterfaceReadsAndFiltersSyntheticLocalFile() throws IOException {
        DemoData data=new DemoData();
        MarketDataProvider provider=new CsvMarketDataProvider(Path.of("src/main/resources/demo-market-prices.csv"));
        List<MarketPriceRecord> rows=provider.fetchPrices(data.product," SYNTHETIC DHAKA ",LocalDate.of(2026,12,2),LocalDate.of(2026,12,3));
        assertEquals(2,rows.size());
        assertEquals(DataProvenance.SIMULATED,rows.get(0).getProvenance());
        assertThrows(UnsupportedOperationException.class,rows::clear);
    }
    @Test void malformedHeaderAndBadPriceProduceMeaningfulIoFailures() throws IOException {
        Path badHeader=file("bad-header.csv","wrong\n");
        assertThrows(IOException.class,()->new CsvPriceReader().read(badHeader));
        Path badPrice=file("bad-price.csv","date,productId,market,priceBdtPerKg,provenance\n2026-12-01,"+PRODUCT_ID+",Synthetic,not-a-number,SIMULATED\n");
        IOException failure=assertThrows(IOException.class,()->new CsvPriceReader().read(badPrice));
        assertTrue(failure.getMessage().contains("row 2"));
        assertNotNull(failure.getCause());
    }
    @Test void duplicateObservationsAreRejected() throws IOException {
        String row="2026-12-01,"+PRODUCT_ID+",Synthetic,30,SIMULATED\n";
        Path duplicate=file("duplicate.csv","date,productId,market,priceBdtPerKg,provenance\n"+row+row);
        assertThrows(IOException.class,()->new CsvPriceReader().read(duplicate));
    }
    @Test void missingFileAndOversizedInputAreRejected() throws IOException {
        assertThrows(IOException.class,()->new CsvPriceReader().read(Path.of("target/does-not-exist.csv")));
        Path oversized=file("oversized.csv","x".repeat(1048577));
        assertThrows(IOException.class,()->new CsvPriceReader().read(oversized));
    }
    @Test void invalidDateAndProvenanceAreRejected() throws IOException {
        for (String[] fields:new String[][]{{"not-date","SIMULATED"},{"2026-12-01","PREDICTED"}}) {
            Path invalid=file("invalid-"+fields[1]+".csv","date,productId,market,priceBdtPerKg,provenance\n"+fields[0]+","+PRODUCT_ID+",Synthetic,30,"+fields[1]+"\n");
            assertThrows(IOException.class,()->new CsvPriceReader().read(invalid));
        }
    }
    @Test void syntheticStrategyImplementsContractWithoutPretendingToPredict() {
        PriceForecastingStrategy strategy=new SyntheticScenarioStrategy(number("35"));
        List<MarketPriceRecord> observations=List.of(new MarketPriceRecord(PRODUCT_ID,"synthetic",LocalDate.of(2026,12,1),number("30"),DataProvenance.SIMULATED));
        PriceForecast scenario=strategy.forecast(observations,LocalDate.of(2026,12,2));
        assertTrue(scenario.getMethod().contains("NOT_A_PREDICTION"));
        assertEquals(DataProvenance.SIMULATED,scenario.getInputProvenance());
        assertEquals(number("35.000000"),scenario.getPredictedPrice());
    }
    @Test void classroomStrategyRejectsRealObservationsAndMissingData() {
        PriceForecastingStrategy strategy=new SyntheticScenarioStrategy(number("35"));
        assertThrows(InsufficientMarketDataException.class,()->strategy.forecast(List.of(),LocalDate.of(2026,12,2)));
        List<MarketPriceRecord> actual=List.of(new MarketPriceRecord(PRODUCT_ID,"synthetic",LocalDate.of(2026,12,1),number("30"),DataProvenance.ACTUAL));
        assertThrows(IllegalArgumentException.class,()->strategy.forecast(actual,LocalDate.of(2026,12,2)));
    }
    @Test void unavailableAiIsExplicitAndCannotMutateItsSnapshot() {
        DemoData data=new DemoData();
        RecommendationContext context=new RecommendationContext(data.batch);
        AIProvider provider=new UnavailableAIProvider();
        AIRecommendation result=provider.recommend(context);
        assertEquals(RecommendationAction.INSUFFICIENT_DATA,result.getAction());
        assertEquals("PROVIDER_UNAVAILABLE",result.getStatus());
        assertEquals(number("1000.000"),data.batch.getRemainingKg());
        assertTrue(data.batch.getReleases().isEmpty());
    }
    @Test void syntheticFallbackCannotInventActionableAiAdvice() {
        assertThrows(IllegalArgumentException.class,()->new AIRecommendation(RecommendationAction.HOLD,"PROVIDER_OK","Fake advice"));
    }
    @Test void scannerRejectsBadValuesAndReadsRealValidatedQuantity() {
        try (Scanner scanner=new Scanner("bad\n-1\n1.0001\n2.500\n")) {
            assertEquals(number("2.500"),StorageConsoleDemo.readQuantity(scanner));
        }
    }
    @Test void basicUtf8FileRoundTripPreservesSummary() throws IOException {
        Path summary=file("utf8.txt","StockPilot synthetic summary: BDT 2100.00\n");
        assertTrue(Files.readString(summary,StandardCharsets.UTF_8).contains("2100.00"));
    }
}

