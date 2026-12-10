package bd.edu.diu.stockpilot.config;
import bd.edu.diu.stockpilot.application.account.*;
import bd.edu.diu.stockpilot.application.inventory.IntakeService;
import bd.edu.diu.stockpilot.application.operations.*;
import bd.edu.diu.stockpilot.infrastructure.persistence.JdbcStorageOperationsRepository;
import bd.edu.diu.stockpilot.repository.*;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Clock;
@Configuration
public class StorageOperationsConfiguration {
    @Bean public ReleaseSalesRepository releaseSalesRepository(JdbcTemplate jdbc) { return new bd.edu.diu.stockpilot.infrastructure.persistence.JdbcReleaseSalesRepository(jdbc); }
    @Bean public StorageOperationsRepository storageOperationsRepository(JdbcTemplate jdbc) { return new JdbcStorageOperationsRepository(jdbc); }
    @Bean public RecordedOperations recordedOperations(TransactionTemplate tx,UserRepository users,StorageOperationsRepository repository,Clock clock) {
        return new RecordedOperations(tx,users,repository,clock);
    }
    @Bean public BatchDomainLoader batchDomainLoader(InventoryRepository inventory,CatalogRepository catalog,UserRepository users,UserFactory factory,StorageOperationsRepository operations,ReleaseSalesRepository exits) {
        return new BatchDomainLoader(inventory,catalog,users,factory,operations,exits);
    }
    @Bean public BillingApplicationService billingApplicationService(StorageOperationsRepository repository,CatalogRepository catalog,AccountService accounts,
            IntakeService intake,BatchDomainLoader loader,RecordedOperations operations,TransactionTemplate tx,Clock clock) {
        return new BillingApplicationService(repository,catalog,accounts,intake,loader,operations,tx,clock);
    }
    @Bean public WithdrawalSalesService withdrawalSalesService(ReleaseSalesRepository exits,StorageOperationsRepository repository,CatalogRepository catalog,AccountService accounts,IntakeService intake,BatchDomainLoader loader,RecordedOperations operations,TransactionTemplate tx,Clock clock) { return new WithdrawalSalesService(exits,repository,catalog,accounts,intake,loader,operations,tx,clock); }
    @Bean public QualityRiskPolicy qualityRiskPolicy(Environment env) {
        return new QualityRiskPolicy(env.getProperty("stockpilot.quality.warning-days",Integer.class,0),env.getProperty("stockpilot.quality.max-age-hours",Long.class,0L));
    }
    @Bean public QualityMonitoringService qualityMonitoringService(StorageOperationsRepository repository,CatalogRepository catalog,AccountService accounts,
            IntakeService intake,BatchDomainLoader loader,RecordedOperations operations,TransactionTemplate tx,Clock clock,QualityRiskPolicy policy) {
        return new QualityMonitoringService(repository,catalog,accounts,intake,loader,operations,tx,clock,policy);
    }
}
