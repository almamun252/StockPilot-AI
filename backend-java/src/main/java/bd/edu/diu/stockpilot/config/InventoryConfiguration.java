package bd.edu.diu.stockpilot.config;
import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.application.inventory.IntakeService;
import bd.edu.diu.stockpilot.infrastructure.persistence.JdbcInventoryRepository;
import bd.edu.diu.stockpilot.repository.*;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Clock;
@Configuration
public class InventoryConfiguration {
    @Bean public InventoryRepository inventoryRepository(JdbcTemplate jdbc) { return new JdbcInventoryRepository(jdbc); }
    @Bean public IntakeService intakeService(InventoryRepository inventory,CatalogRepository catalog,UserRepository users,
            AccountService accounts,UserFactory factory,TransactionTemplate transactions,Clock clock) {
        return new IntakeService(inventory,catalog,users,accounts,factory,transactions,clock);
    }
}
