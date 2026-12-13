package bd.edu.diu.stockpilot.config;
import bd.edu.diu.stockpilot.application.owned.*;
import bd.edu.diu.stockpilot.application.account.AccountService;
import bd.edu.diu.stockpilot.application.advisor.UserAISettingsService;
import bd.edu.diu.stockpilot.application.inventory.IntakeService;
import bd.edu.diu.stockpilot.application.market.MarketApplicationService;
import bd.edu.diu.stockpilot.application.operations.RecordedOperations;
import bd.edu.diu.stockpilot.repository.*;
import bd.edu.diu.stockpilot.infrastructure.persistence.JdbcOwnedStorageRepository;
import bd.edu.diu.stockpilot.infrastructure.ai.*;
import bd.edu.diu.stockpilot.infrastructure.demo.DemoEnvironment;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import java.time.Clock;
@Configuration
public class OwnedStorageConfiguration {
    @Bean public OwnedStorageRepository ownedStorageRepository(JdbcTemplate jdbc) {
        return new JdbcOwnedStorageRepository(jdbc);
    }
    @Bean public OwnedInventoryService ownedInventoryService(AccountService accounts,OwnedStorageRepository repository,CatalogRepository catalog,RecordedOperations operations,TransactionTemplate tx,Clock clock,BookingLedger bookings) {
        return new OwnedInventoryService(accounts,repository,catalog,operations,tx,clock,bookings);
    }
    @Bean public WarehouseBusinessService warehouseBusinessService(AccountService accounts,OwnedInventoryService inventory,OwnedStorageRepository repository,CatalogRepository catalog,RecordedOperations operations,TransactionTemplate tx,Clock clock) {
        return new WarehouseBusinessService(accounts,inventory,repository,catalog,operations,tx,clock);
    }
    @Bean public OwnedAnalysisService ownedAnalysisService(OwnedInventoryService inventory,OwnedStorageRepository repository,MarketRepository market,MarketApplicationService forecasts,CatalogRepository catalog,RecordedOperations operations,TransactionTemplate tx,JsonMapper json,Clock clock,DemoEnvironment demo) {
        return new OwnedAnalysisService(inventory,repository,market,forecasts,catalog,operations,tx,json,clock,demo);
    }
    @Bean public ProductCareService productCareService(OwnedInventoryService inventory,WarehouseBusinessService business,OwnedStorageRepository repository,AccountService accounts,CatalogRepository catalog,IntakeService intake,StorageOperationsRepository storage,AdvisorRepository usage,UserAISettingsService credentials,AISettings settings,Environment environment,TransactionTemplate tx,RecordedOperations operations,JsonMapper json,Clock clock) {
        String endpoint=environment.matchesProfiles("test")?environment.getProperty("stockpilot.ai.test-endpoint","https://generativelanguage.googleapis.com"):"https://generativelanguage.googleapis.com";
        return new ProductCareService(inventory,business,repository,accounts,catalog,intake,storage,usage,credentials,settings,selected->new GeminiProvider(selected,json,endpoint),tx,operations,json,clock);
    }
    @Bean public OwnedAlertsService ownedAlertsService(OwnedInventoryService inventory,WarehouseBusinessService business,OwnedStorageRepository repository,TransactionTemplate tx,Clock clock,MarketRepository markets,DemoEnvironment demo,JsonMapper json) {
        return new OwnedAlertsService(inventory,business,repository,tx,clock,markets,demo,json);
    }
}
