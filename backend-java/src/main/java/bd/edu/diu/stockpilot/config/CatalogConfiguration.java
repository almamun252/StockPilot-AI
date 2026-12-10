package bd.edu.diu.stockpilot.config;
import bd.edu.diu.stockpilot.application.account.AccountService;
import bd.edu.diu.stockpilot.application.catalog.*;
import bd.edu.diu.stockpilot.infrastructure.persistence.JdbcCatalogRepository;
import bd.edu.diu.stockpilot.repository.*;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Clock;
@Configuration
public class CatalogConfiguration {
    @Bean public StorageUnitFactory storageUnitFactory() { return new StorageUnitFactory(); }
    @Bean public CatalogRepository catalogRepository(JdbcTemplate jdbc,StorageUnitFactory factory) { return new JdbcCatalogRepository(jdbc,factory); }
    @Bean public CatalogService catalogService(CatalogRepository catalog,UserRepository users,AccountService accounts,
            TransactionTemplate transactions,StorageUnitFactory factory,Clock clock) {
        return new CatalogService(catalog,users,accounts,transactions,factory,clock);
    }
}
