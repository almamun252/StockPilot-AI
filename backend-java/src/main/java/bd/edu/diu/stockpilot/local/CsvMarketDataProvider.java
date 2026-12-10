package bd.edu.diu.stockpilot.local;

import bd.edu.diu.stockpilot.domain.market.MarketPriceRecord;
import bd.edu.diu.stockpilot.domain.port.MarketDataProvider;
import bd.edu.diu.stockpilot.domain.product.Product;
import bd.edu.diu.stockpilot.util.CsvPriceReader;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.*;

public final class CsvMarketDataProvider implements MarketDataProvider {
    private final Path file;
    public CsvMarketDataProvider(Path file) { this.file = Objects.requireNonNull(file); }
    @Override
    public List<MarketPriceRecord> fetchPrices(Product product, String market, LocalDate from, LocalDate to) throws IOException {
        Objects.requireNonNull(product);
        if (Objects.requireNonNull(from).isAfter(Objects.requireNonNull(to))) {
            throw new IllegalArgumentException("Invalid requested date range");
        }
        String normalized = CsvPriceReader.normalizeMarketName(market);
        List<MarketPriceRecord> selected = new ArrayList<>();
        for (MarketPriceRecord record : new CsvPriceReader().read(file)) {
            if (record.getProductId().equals(product.getId()) && record.getMarket().equals(normalized)
                    && !record.getBusinessDate().isBefore(from) && !record.getBusinessDate().isAfter(to)) {
                selected.add(record);
            }
        }
        return List.copyOf(selected);
    }
}

