package bd.edu.diu.stockpilot.infrastructure.persistence;
import bd.edu.diu.stockpilot.domain.port.MarketDataProvider;
import bd.edu.diu.stockpilot.domain.market.MarketPriceRecord;
import bd.edu.diu.stockpilot.domain.product.Product;
import bd.edu.diu.stockpilot.domain.enums.DataProvenance;
import bd.edu.diu.stockpilot.repository.MarketRepository;
import bd.edu.diu.stockpilot.application.market.MarketApplicationService;
import bd.edu.diu.stockpilot.util.Checks;
import java.time.LocalDate;
import java.util.List;

/** Provider adapter reads retained observations; future external adapters need no domain change. */
public final class PersistedMarketDataProvider implements MarketDataProvider {
    private final MarketRepository repository;
    private final String priceType;
    private final DataProvenance provenance;
    public PersistedMarketDataProvider(MarketRepository repository,String priceType,DataProvenance provenance) {
        this.repository=java.util.Objects.requireNonNull(repository); this.priceType=priceType; this.provenance=java.util.Objects.requireNonNull(provenance);
        if (!java.util.Set.of("WHOLESALE","RETAIL").contains(priceType)) { throw new IllegalArgumentException("Invalid price type"); }
    }
    @Override public List<MarketPriceRecord> fetchPrices(Product product,String market,LocalDate from,LocalDate to) {
        if (from.isAfter(to)) { throw new IllegalArgumentException("Reversed date range"); }
        var rows=repository.series(product.getId(),Checks.id(market),priceType,provenance,from,to);
        if (rows.size()>3660) { throw new IllegalArgumentException("Market series exceeds3660 rows"); }
        return MarketApplicationService.domainRows(rows);
    }
}
