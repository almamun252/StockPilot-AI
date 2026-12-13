package bd.edu.diu.stockpilot.config;
import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.application.inventory.IntakeService;
import bd.edu.diu.stockpilot.application.inventory.BookingService;
import bd.edu.diu.stockpilot.application.inventory.ProductOverviewService;
import bd.edu.diu.stockpilot.application.owned.OwnedInventoryService;
import bd.edu.diu.stockpilot.application.operations.BatchDomainLoader;
import bd.edu.diu.stockpilot.infrastructure.demo.DemoEnvironment;
import bd.edu.diu.stockpilot.application.operations.RecordedOperations;
import bd.edu.diu.stockpilot.infrastructure.persistence.JdbcBookingLedger;
import tools.jackson.databind.json.JsonMapper;
import bd.edu.diu.stockpilot.infrastructure.persistence.JdbcInventoryRepository;
import bd.edu.diu.stockpilot.repository.*;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Clock;
@Configuration
public class InventoryConfiguration {
    @Bean public InventoryRepository inventoryRepository(JdbcTemplate jdbc) { return new JdbcInventoryRepository(jdbc); }
    @Bean public BookingLedger bookingLedger(JdbcTemplate jdbc, JsonMapper json) { return new JdbcBookingLedger(jdbc,json); }
    @Bean public BookingService bookingService(AccountService accounts, CatalogRepository catalog, OwnedStorageRepository owned,
            BookingLedger ledger, IntakeService intake, InventoryRepository inventory, RecordedOperations operations,
            StorageOperationsRepository notifications, TransactionTemplate transactions, Clock clock) {
        return new BookingService(accounts,catalog,owned,ledger,intake,inventory,operations,notifications,transactions,clock);
    }
    @Bean public ProductOverviewService productOverview(OwnedInventoryService owned, IntakeService intake,
            BookingLedger ledger, StorageOperationsRepository storage, BatchDomainLoader batches,
            MarketRepository market, DemoEnvironment demo, TransactionTemplate transactions, Clock clock) {
        return new ProductOverviewService(owned,intake,ledger,storage,batches,market,demo,transactions,clock);
    }
    @Bean public IntakeService intakeService(InventoryRepository inventory,CatalogRepository catalog,UserRepository users,
            AccountService accounts,UserFactory factory,TransactionTemplate transactions,Clock clock,BookingLedger bookings) {
        return new IntakeService(inventory,catalog,users,accounts,factory,transactions,clock,bookings);
    }
}
