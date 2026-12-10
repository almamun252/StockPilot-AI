package bd.edu.diu.stockpilot.domain.port;

import bd.edu.diu.stockpilot.domain.market.MarketPriceRecord;
import bd.edu.diu.stockpilot.domain.product.Product;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

public interface MarketDataProvider {
    List<MarketPriceRecord> fetchPrices(Product product, String market, LocalDate from, LocalDate to) throws IOException;
}

