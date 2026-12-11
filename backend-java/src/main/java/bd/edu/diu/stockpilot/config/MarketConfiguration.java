package bd.edu.diu.stockpilot.config;
import bd.edu.diu.stockpilot.application.account.AccountService;
import bd.edu.diu.stockpilot.application.inventory.IntakeService;
import bd.edu.diu.stockpilot.application.operations.*;
import bd.edu.diu.stockpilot.application.market.*;
import bd.edu.diu.stockpilot.infrastructure.persistence.*;
import bd.edu.diu.stockpilot.repository.*;
import bd.edu.diu.stockpilot.domain.port.MarketDataProvider;
import bd.edu.diu.stockpilot.domain.enums.DataProvenance;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Clock;
@Configuration
public class MarketConfiguration {
    @Bean public MarketRepository marketRepository(JdbcTemplate jdbc) { return new JdbcMarketRepository(jdbc); }
    @Bean public MarketDataProvider persistedMarketDataProvider(MarketRepository repository) { return new PersistedMarketDataProvider(repository,"WHOLESALE",DataProvenance.ACTUAL); }
    @Bean public MarketApplicationService marketApplicationService(MarketRepository repository,CatalogRepository catalog,AccountService accounts,RecordedOperations operations,TransactionTemplate tx,Clock clock) { return new MarketApplicationService(repository,catalog,accounts,operations,tx,clock); }
    @Bean public InventoryProfitProjectionService inventoryProfitProjectionService(AccountService accounts,IntakeService intake,CatalogRepository catalog,MarketRepository markets,StorageOperationsRepository storage,ReleaseSalesRepository sales,BatchDomainLoader loader,TransactionTemplate tx,Clock clock,bd.edu.diu.stockpilot.infrastructure.demo.DemoEnvironment demo) { return new InventoryProfitProjectionService(accounts,intake,catalog,markets,storage,sales,loader,tx,clock,demo.enabled()); }
}
